package com.caseintake.service;

import com.caseintake.client.LlmProvider;
import com.caseintake.exception.LlmException;
import com.caseintake.model.catalog.FieldCatalog;
import com.caseintake.model.catalog.FieldDefinition;
import com.caseintake.model.document.SourceDocument;
import com.caseintake.model.llm.CallKey;
import com.caseintake.model.llm.LlmRequest;
import com.caseintake.model.llm.LlmResponse;
import com.caseintake.model.result.CaseResult;
import com.caseintake.model.result.DocumentResult;
import com.caseintake.model.result.DuplicateReport;
import com.caseintake.model.result.FieldResult;
import com.caseintake.model.result.FieldStatus;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/**
 * Asks the model which reports describe the same case, from the extracted values of every case. It
 * names no field: each value is listed under its catalog label.
 */
@Component
public class DuplicateDetector {

    /** The recordings of this step are filed under this name instead of a document's. */
    public static final String RECORDING = "_duplicates";

    private static final Set<String> CONFIDENCE = Set.of("high", "medium", "low");

    private final ObjectMapper mapper = new ObjectMapper();
    private final String instructions = loadTemplate();

    public DuplicateReport detect(List<SourceDocument> documents, List<DocumentResult> results,
                                  FieldCatalog catalog, LlmProvider provider) {
        List<DocumentResult> withCases = results.stream().filter(result -> !result.cases().isEmpty()).toList();
        if (withCases.size() < 2) {
            return new DuplicateReport(List.of());
        }
        String cases = withCases.stream()
                .flatMap(result -> result.cases().stream().map(item -> describeCase(result, item, catalog)))
                .collect(Collectors.joining("\n"));
        // the hash covers the documents, not the extracted values, so replay survives a catalog change
        LlmRequest request = new LlmRequest(new CallKey(RECORDING, CallKey.Stage.DUPLICATES, 0, 1),
                fingerprintOf(documents), instructions, cases, responseSchema());
        LlmResponse response = provider.complete(request)
                .orElseThrow(() -> new LlmException("No recording of the duplicate comparison"));
        provider.documentCompleted(RECORDING);
        Set<String> known = withCases.stream().map(DocumentResult::documentId).collect(Collectors.toSet());
        return removeInvalidGroups(parseReport(response.text()), known);
    }

    /** Keeps only groups of at least two different documents that really exist, in a stable order. */
    public static DuplicateReport removeInvalidGroups(DuplicateReport report, Set<String> known) {
        List<DuplicateReport.Group> groups = new ArrayList<>();
        if (report.groups() != null) {
            report.groups().forEach(group -> {
                List<String> ids = group.documentIds() == null ? List.of()
                        : group.documentIds().stream().filter(known::contains).distinct().sorted().toList();
                if (ids.size() >= 2) {
                    String confidence = CONFIDENCE.contains(group.confidence()) ? group.confidence() : "low";
                    groups.add(new DuplicateReport.Group(ids, confidence, group.reason()));
                }
            });
        }
        groups.sort(Comparator.comparing(group -> String.join(",", group.documentIds())));
        return new DuplicateReport(groups);
    }

    private static String describeCase(DocumentResult result, CaseResult item, FieldCatalog catalog) {
        StringBuilder text = new StringBuilder("Report ").append(result.documentId())
                .append(", case ").append(item.caseIndex() + 1).append('\n');
        for (FieldDefinition field : catalog.fields()) {
            FieldResult value = item.fields().get(field.id());
            if (value != null && value.status() == FieldStatus.EXTRACTED) {
                text.append("  ").append(field.label()).append(": ").append(value.value()).append('\n');
            }
        }
        return text.toString();
    }

    private DuplicateReport parseReport(String text) {
        try {
            return mapper.readValue(text, DuplicateReport.class);
        } catch (JsonProcessingException e) {
            throw new LlmException("The duplicate comparison could not be read: not valid JSON", e);
        }
    }

    private JsonNode responseSchema() {
        try {
            return mapper.readTree("""
                    {"type":"object","required":["groups"],"properties":{"groups":{"type":"array","items":{
                      "type":"object","required":["document_ids","confidence","reason"],"properties":{
                        "document_ids":{"type":"array","items":{"type":"string"}},
                        "confidence":{"type":"string","enum":["high","medium","low"]},
                        "reason":{"type":"string"}}}}}}""");
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("The duplicate schema is not valid JSON", e);
        }
    }

    private static String fingerprintOf(List<SourceDocument> documents) {
        String all = documents.stream().map(document -> document.id() + document.sha256())
                .collect(Collectors.joining());
        try {
            return HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(all.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is required by the Java platform", e);
        }
    }

    private static String loadTemplate() {
        try (InputStream stream = DuplicateDetector.class.getResourceAsStream("/prompts/duplicates.txt")) {
            if (stream == null) {
                throw new IllegalStateException("Missing prompt template for duplicates");
            }
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8).replace("\r\n", "\n");
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read the duplicates prompt", e);
        }
    }
}
