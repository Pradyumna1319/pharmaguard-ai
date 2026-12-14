package com.caseintake.service.extraction;

import com.caseintake.client.LlmProvider;
import com.caseintake.dto.ModelAnswers;
import com.caseintake.exception.LlmException;
import com.caseintake.model.catalog.FieldCatalog;
import com.caseintake.model.catalog.FieldDefinition;
import com.caseintake.model.document.SourceDocument;
import com.caseintake.model.llm.CallKey;
import com.caseintake.model.llm.LlmRequest;
import com.caseintake.model.llm.LlmResponse;
import com.caseintake.model.result.CaseResult;
import com.caseintake.model.result.DocumentResult;
import com.caseintake.model.result.FieldResult;
import com.caseintake.model.result.FieldStatus;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/** One general path for every document: find the cases, then one extraction per case. */
@Component
public class ExtractionPipeline {

    private static final Logger LOG = LoggerFactory.getLogger(ExtractionPipeline.class);

    /** How often an answer that cannot be read is asked for again. */
    private static final int READ_TRIES = 2;

    private final PromptBuilder prompts;
    private final ResponseSchemas schemas;
    private final CaseDetector detector;
    private final FieldResultBuilder assembler;
    private final ObjectMapper mapper = new ObjectMapper();

    public ExtractionPipeline(PromptBuilder prompts, ResponseSchemas schemas, CaseDetector detector,
                       FieldResultBuilder assembler) {
        this.prompts = prompts;
        this.schemas = schemas;
        this.detector = detector;
        this.assembler = assembler;
    }

    public DocumentResult extractDocument(SourceDocument document, FieldCatalog catalog, LlmProvider provider) {
        if (document.text().isBlank()) {
            return new DocumentResult(document.id(), catalog.version(), null,
                    List.of("unsupported_format"), List.of());
        }
        ModelCalls caseSearchCalls = new ModelCalls(document, CallKey.Stage.FIND_CASES, 0, provider);
        Reply<ModelAnswers.CaseSearch> search = caseSearchCalls
                .askModel(prompts.systemPrompt(), prompts.caseSearchPrompt(document), schemas.caseSearchSchema(),
                        ModelAnswers.CaseSearch.class)
                .orElseThrow(() -> missingRecording(document));
        List<ModelAnswers.Patient> patients = Optional.ofNullable(search.answer().patients()).orElse(List.of());
        CaseDetector.Detection detection = detector.detect(patients);
        LOG.debug("{}: case search found {} patient(s), {} qualify as cases", document.id(), patients.size(),
                detection.cases().size());

        List<CaseResult> cases = new ArrayList<>();
        for (ModelAnswers.Patient patient : detection.cases()) {
            cases.add(extractCase(document, catalog, patient, cases.size(), provider));
        }
        provider.documentCompleted(document.id());
        return new DocumentResult(document.id(), catalog.version(), search.model(), detection.flags(), cases);
    }

    private CaseResult extractCase(SourceDocument document, FieldCatalog catalog, ModelAnswers.Patient patient,
                               int index, LlmProvider provider) {
        ModelCalls calls = new ModelCalls(document, CallKey.Stage.EXTRACT, index, provider);
        String who = patient.label() + " - " + patient.description();
        List<FieldDefinition> fields = catalog.fields();
        Map<String, ModelAnswers.Answer> answers = new HashMap<>(calls
                .askModel(prompts.extractionSystemPrompt(catalog, fields), prompts.extractionPrompt(document, who),
                        schemas.extractionSchema(fields),
                        ModelAnswers.Extraction.class)
                .map(reply -> answersOf(reply.answer()))
                .orElseThrow(() -> missingRecording(document)));

        List<FieldDefinition> unquoted = fields.stream()
                .filter(field -> assembler.needsBetterQuote(document, field, answers.get(field.id())))
                .toList();
        if (!unquoted.isEmpty()) {
            LOG.info("{} case {}: asking again for quotes of {}", document.id(), index,
                    unquoted.stream().map(FieldDefinition::id).toList());
            Map<String, ModelAnswers.Answer> second = calls
                    .askModel(prompts.extractionSystemPrompt(catalog, unquoted), prompts.quoteRetryPrompt(document, who),
                            schemas.extractionSchema(unquoted),
                            ModelAnswers.Extraction.class)
                    .map(reply -> answersOf(reply.answer()))
                    .orElse(Map.of());
            for (FieldDefinition field : unquoted) {
                ModelAnswers.Answer better = second.get(field.id());
                // only take the second answer if it actually fixes the quote
                if (better != null && !assembler.needsBetterQuote(document, field, better)) {
                    answers.put(field.id(), better);
                }
            }
        }

        LinkedHashMap<String, FieldResult> results = new LinkedHashMap<>();
        fields.forEach(field -> results.put(field.id(),
                assembler.buildResult(document, field, answers.get(field.id()))));
        // ids only: which fields need a look, never what they contain
        LOG.debug("{} case {}: statuses {}", document.id(), index, results.values().stream()
                .collect(Collectors.groupingBy(FieldResult::status, Collectors.counting())));
        LOG.debug("{} case {}: not extracted {}", document.id(), index, results.entrySet().stream()
                .filter(entry -> entry.getValue().status() != FieldStatus.EXTRACTED)
                .map(Map.Entry::getKey).toList());
        return new CaseResult(index, patient.label(), results);
    }

    private static Map<String, ModelAnswers.Answer> answersOf(ModelAnswers.Extraction extraction) {
        return extraction.fields() == null ? Map.of() : extraction.fields();
    }

    private static LlmException missingRecording(SourceDocument document) {
        return new LlmException("No recording for document " + document.id()
                + "; run the pipeline with a key to record it");
    }

    private record Reply<T>(String model, T answer) {
    }

    /** Numbers the calls of one stage, so recordings are read back in the order they were made. */
    private final class ModelCalls {

        private final SourceDocument document;
        private final CallKey.Stage stage;
        private final int caseIndex;
        private final LlmProvider provider;
        private int attempt;

        ModelCalls(SourceDocument document, CallKey.Stage stage, int caseIndex, LlmProvider provider) {
            this.document = document;
            this.stage = stage;
            this.caseIndex = caseIndex;
            this.provider = provider;
        }

        <T> Optional<Reply<T>> askModel(String system, String prompt, JsonNode schema, Class<T> type) {
            String problem = null;
            for (int read = 0; read < READ_TRIES; read++) {
                CallKey key = new CallKey(document.id(), stage, caseIndex, ++attempt);
                Optional<LlmResponse> response = provider.complete(
                        new LlmRequest(key, document.sha256(), system, prompt, schema));
                if (response.isEmpty()) {
                    return Optional.empty();
                }
                try {
                    T answer = mapper.readValue(response.get().text(), type);
                    if (answer != null) {
                        return Optional.of(new Reply<>(response.get().model(), answer));
                    }
                    problem = "empty answer";
                } catch (JsonProcessingException e) {
                    // the parser's message can quote the answer, which holds patient data
                    problem = "not valid JSON";
                    LOG.warn("{} {}: the model's answer is not valid JSON", document.id(), key.fileStem());
                }
            }
            throw new LlmException("The model's answer for " + document.id() + " could not be read: " + problem);
        }
    }
}
