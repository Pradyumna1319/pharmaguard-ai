package com.caseintake.service;

import com.caseintake.config.PipelineProperties;
import com.caseintake.dto.ApiResponses;
import com.caseintake.exception.InvalidReviewException;
import com.caseintake.exception.NotFoundException;
import com.caseintake.model.catalog.FieldCatalog;
import com.caseintake.model.catalog.FieldDefinition;
import com.caseintake.model.document.SourceDocument;
import com.caseintake.model.result.CaseResult;
import com.caseintake.model.result.Confidence;
import com.caseintake.model.result.DocumentResult;
import com.caseintake.model.result.DuplicateReport;
import com.caseintake.model.result.FieldResult;
import com.caseintake.model.result.FieldStatus;
import com.caseintake.model.review.Review;
import com.caseintake.model.review.ReviewAction;
import com.caseintake.repository.CatalogLoader;
import com.caseintake.repository.DocumentReader;
import com.caseintake.repository.ReviewStore;
import com.caseintake.util.LogSanitizer;
import com.caseintake.validation.ValueValidator;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/** Serves documents, their committed outputs and the reviews. Reads the files on every request; never calls a model. */
@Service
public class DocumentService {

    private static final Pattern SUBJECT = Pattern.compile("(?im)^(?:Subject|Re):\\s*(.+)$");
    private static final int TITLE_LENGTH = 90;
    private static final Logger LOG = LoggerFactory.getLogger(DocumentService.class);

    private final PipelineProperties settings;
    private final DocumentReader reader;
    private final CatalogLoader catalogLoader;
    private final ObjectMapper mapper = new ObjectMapper();

    private final ReviewStore reviews;
    private final ValueValidator validator;

    public DocumentService(PipelineProperties settings, DocumentReader reader, CatalogLoader catalogLoader,
                    ReviewStore reviews, ValueValidator validator) {
        this.reviews = reviews;
        this.validator = validator;
        this.settings = settings;
        this.reader = reader;
        this.catalogLoader = catalogLoader;
    }

    public List<ApiResponses.Summary> listDocuments() {
        FieldCatalog catalog = catalogLoader.load(settings.catalog());
        return readDocuments().stream()
                .map(document -> summarise(document, catalog))
                .toList();
    }

    /** A damaged output or review file is reported on its own document; the others still load. */
    private ApiResponses.Summary summarise(SourceDocument document, FieldCatalog catalog) {
        try {
            Optional<DocumentResult> output = readOutput(document.id()).map(result -> addMissingFields(result, catalog));
            Map<Integer, Map<String, Review>> decided = output.map(reviews::activeDecisions).orElse(Map.of());
            return new ApiResponses.Summary(document.id(), titleOf(document.text()),
                    output.map(result -> result.cases().size()).orElse(null),
                    output.map(DocumentResult::flags).orElse(List.of()),
                    decided.values().stream().mapToInt(Map::size).sum(),
                    output.map(result -> result.cases().size() * catalog.fields().size()).orElse(0),
                    output.map(result -> countFieldsToCheck(result, decided)).orElse(0));
        } catch (UncheckedIOException e) {
            LOG.error("{}: its output or review file cannot be read ({})", document.id(),
                    e.getCause().getClass().getSimpleName());
            return new ApiResponses.Summary(document.id(), titleOf(document.text()), null,
                    List.of("output_unreadable"), 0, 0, 0);
        }
    }

    private List<SourceDocument> readDocuments() {
        return reader.readAll(settings.documents(), settings.stretchDocuments());
    }

    /** The duplicate groups of the latest run; none when there is no file. */
    public DuplicateReport getDuplicates() {
        Path file = settings.output().resolve("duplicates.json");
        if (!Files.exists(file)) {
            return new DuplicateReport(List.of());
        }
        try {
            return mapper.readValue(file.toFile(), DuplicateReport.class);
        } catch (IOException e) {
            throw new UncheckedIOException("The duplicate report cannot be read", e);
        }
    }

    /** Fields still to be reviewed that are conflicting or less than certain. */
    private static int countFieldsToCheck(DocumentResult result, Map<Integer, Map<String, Review>> decided) {
        return (int) result.cases().stream()
                .flatMap(item -> item.fields().entrySet().stream()
                        .filter(entry -> !decided.getOrDefault(item.caseIndex(), Map.of()).containsKey(entry.getKey())))
                .map(Map.Entry::getValue)
                .filter(field -> field.status() == FieldStatus.CONFLICT
                        || field.confidence() == Confidence.LOW || field.confidence() == Confidence.MEDIUM)
                .count();
    }

    public ApiResponses.Detail getDocument(String id) {
        // only ids that are really in the folder are accepted, so an id can never name another path
        SourceDocument document = readDocuments().stream()
                .filter(candidate -> candidate.id().equals(id))
                .findFirst()
                .orElseThrow(() -> new NotFoundException("No document " + id));
        FieldCatalog catalog = catalogLoader.load(settings.catalog());
        DocumentResult output = readOutput(id).map(result -> addMissingFields(result, catalog)).orElse(null);
        return new ApiResponses.Detail(id, titleOf(document.text()), document.text(), output,
                output == null ? Map.of() : reviews.activeDecisions(output));
    }

    /** Records a decision after checking it against the case, the field and the catalog. */
    public ApiResponses.Detail applyReview(String id, int caseIndex, String fieldId, ApiResponses.ReviewRequest request) {
        ApiResponses.Detail detail = getDocument(id);
        if (request.action() == null) {
            throw new InvalidReviewException("action is required: accept, reject, edit or reset");
        }
        CaseResult item = Optional.ofNullable(detail.output()).stream()
                .flatMap(result -> result.cases().stream())
                .filter(candidate -> candidate.caseIndex() == caseIndex)
                .findFirst()
                .orElseThrow(() -> new NotFoundException("No case " + caseIndex + " in " + id));
        FieldResult result = item.fields().get(fieldId);
        if (result == null) {
            throw new NotFoundException("No field " + fieldId);
        }
        if (request.action() == ReviewAction.REJECT && result.status() != FieldStatus.EXTRACTED) {
            throw new InvalidReviewException("There is no model value to reject.");
        }
        LOG.info("{} case {}: {} on field {}", id, caseIndex, request.action(), LogSanitizer.sanitize(fieldId));
        reviews.save(id, caseIndex, fieldId,
                new Review(request.action(), validateEditedValue(fieldId, request), reviews.fingerprintOf(result)));
        return getDocument(id);
    }

    /** An edit must satisfy the same catalog rules as a model value. Other actions carry no value. */
    private JsonNode validateEditedValue(String fieldId, ApiResponses.ReviewRequest request) {
        if (request.action() != ReviewAction.EDIT) {
            return null;
        }
        FieldDefinition field = catalogLoader.load(settings.catalog()).fields().stream()
                .filter(candidate -> candidate.id().equals(fieldId))
                .findFirst()
                .orElseThrow(() -> new NotFoundException("No field " + fieldId));
        validator.validate(field, request.value()).ifPresent(problem -> {
            throw new InvalidReviewException(field.label() + ": " + problem);
        });
        return request.value();
    }

    public static String titleOf(String text) {
        Matcher subject = SUBJECT.matcher(text);
        String title = subject.find()
                ? subject.group(1)
                : text.lines().filter(line -> !line.isBlank()).findFirst().orElse("Untitled");
        title = title.strip();
        return title.length() <= TITLE_LENGTH ? title : title.substring(0, TITLE_LENGTH - 1) + "…";
    }

    private Optional<DocumentResult> readOutput(String id) {
        Path file = settings.output().resolve(id + ".json");
        if (!Files.exists(file)) {
            return Optional.empty();
        }
        try {
            return Optional.of(mapper.readValue(file.toFile(), DocumentResult.class));
        } catch (IOException e) {
            throw new UncheckedIOException("The output of " + id + " cannot be read", e);
        }
    }

    /** A field added to the catalog after the run is shown as unknown rather than left out. */
    private DocumentResult addMissingFields(DocumentResult result, FieldCatalog catalog) {
        List<CaseResult> cases = result.cases().stream().map(item -> {
            LinkedHashMap<String, FieldResult> fields = new LinkedHashMap<>();
            catalog.fields().forEach(field -> fields.put(field.id(), item.fields().getOrDefault(field.id(),
                    FieldResult.unknown("Not in this output. Run the pipeline again to fill it."))));
            return new CaseResult(item.caseIndex(), item.label(), fields);
        }).toList();
        return new DocumentResult(result.documentId(), result.catalogVersion(), result.model(),
                result.flags() == null ? List.of() : result.flags(), cases);
    }
}
