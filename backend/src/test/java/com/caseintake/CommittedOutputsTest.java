package com.caseintake;

import static org.assertj.core.api.Assertions.assertThat;

import com.caseintake.extraction.model.Confidence;
import com.caseintake.extraction.model.DocumentResult;
import com.caseintake.extraction.model.FieldResult;
import com.caseintake.extraction.validation.DateMention;
import com.caseintake.extraction.validation.NumberMention;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.networknt.schema.JsonSchema;
import com.networknt.schema.JsonSchemaFactory;
import com.networknt.schema.SpecVersion;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;

/**
 * Checks every result in out/, however many there are, so that nothing untested is committed. It does
 * not depend on the catalog, which may change, or on any particular document. It proves the results are
 * well formed and grounded, not that the values are right: that needs answers or a person.
 */
class CommittedOutputsTest {

    private final ObjectMapper mapper = new ObjectMapper();

    @TestFactory
    Stream<DynamicTest> everyResultInOutIsWellFormedAndGrounded() throws IOException {
        List<Path> outputs;
        try (Stream<Path> files = Files.list(RepositoryFiles.path("out"))) {
            outputs = files.filter(file -> file.toString().endsWith(".json"))
                    .filter(file -> !file.getFileName().toString().equals("duplicates.json"))
                    .sorted()
                    .toList();
        }
        return outputs.stream().map(file -> DynamicTest.dynamicTest(file.getFileName().toString(), () -> check(file)));
    }

    private void check(Path file) throws IOException {
        try (InputStream schema = Files.newInputStream(RepositoryFiles.path("schema/extraction.schema.json"))) {
            JsonSchema rules = JsonSchemaFactory.getInstance(SpecVersion.VersionFlag.V7).getSchema(schema);
            assertThat(rules.validate(mapper.readTree(file.toFile()))).isEmpty();
        }
        // reading the file also enforces which statuses may carry a value, confidence or quotes
        DocumentResult result = mapper.readValue(file.toFile(), DocumentResult.class);
        assertThat(file.getFileName().toString()).isEqualTo(result.documentId() + ".json");

        String text = text(result.documentId());
        int[] points = text.codePoints().toArray();
        result.cases().forEach(item -> item.fields().forEach((id, field) -> {
            String where = result.documentId() + " case " + item.caseIndex() + " " + id;
            if (field.provenance() != null) {
                field.provenance().forEach(quote -> assertThat(
                        new String(points, quote.start(), quote.end() - quote.start()))
                        .as(where).isEqualTo(quote.quote()));
            }
            checkConfidence(where, field);
        }));
    }

    /** A date or number that no quote writes out was worked out, so it must not be high. */
    private void checkConfidence(String where, FieldResult field) {
        if (field.confidence() != Confidence.HIGH) {
            return;
        }
        if (field.value().isNumber()) {
            assertThat(field.provenance()).as(where)
                    .anyMatch(quote -> NumberMention.writes(quote.quote(), field.value().decimalValue()));
        } else if (field.value().isTextual() && field.value().asText().matches("\\d{4}-\\d{2}-\\d{2}")) {
            LocalDate date = LocalDate.parse(field.value().asText());
            assertThat(field.provenance()).as(where).anyMatch(quote -> DateMention.writes(quote.quote(), date));
        }
    }

    private String text(String documentId) throws IOException {
        for (String folder : List.of("documents", "documents/stretch")) {
            Path file = RepositoryFiles.path(folder + "/" + documentId + ".txt");
            if (Files.exists(file)) {
                return Files.readString(file);
            }
        }
        // only an image-only document has no text, and then there is nothing it can quote
        assertThat(RepositoryFiles.path("documents/stretch/" + documentId + ".pdf")).exists();
        return "";
    }
}
