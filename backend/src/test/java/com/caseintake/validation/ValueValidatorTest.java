package com.caseintake.validation;

import static org.assertj.core.api.Assertions.assertThat;

import com.caseintake.RepositoryFiles;
import com.caseintake.model.catalog.FieldDefinition;
import com.caseintake.model.catalog.FieldType;
import com.caseintake.repository.CatalogLoader;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

public class ValueValidatorTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final ValueValidator validator = new ValueValidator();

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "STRING      | \"AB\"          | true",
            "STRING      | \"ab\"          | false",
            "STRING      | \"\"            | false",
            "INTEGER     | 10            | true",
            "INTEGER     | 10.5          | false",
            "INTEGER     | \"10\"          | false",
            "INTEGER     | 101           | false",
            "NUMBER      | 0.25          | true",
            "NUMBER      | -1            | false",
            "DATE        | \"2026-02-28\"  | true",
            "DATE        | \"2026-02-30\"  | false",
            "DATE        | \"28/02/2026\"  | false",
            "CODED       | \"a\"           | true",
            "CODED       | \"z\"           | false",
            "CODED_MULTI | [\"a\",\"b\"]     | true",
            "CODED_MULTI | []            | false",
            "CODED_MULTI | [\"none\"]      | true",
            "CODED_MULTI | [\"none\",\"a\"]  | false",
            "CODED_MULTI | [\"a\",\"a\"]     | false",
            "STRING_LIST | []            | true",
            "STRING_LIST | [\"x\",\"y\"]     | true",
            "STRING_LIST | [1]           | false",
            "STRING_LIST | \"x\"           | false"
    })
    public void appliesTheRulesOfEachType(FieldType type, String json, boolean valid) throws IOException {
        assertThat(validator.validate(field(type), MAPPER.readTree(json)).isEmpty()).isEqualTo(valid);
    }

    /** Guards against being stricter than the answer keys: every accepted value must pass. */
    @Test
    public void acceptsTheFirstAcceptedValueOfEverySuppliedAnswer() throws IOException {
        var catalog = new CatalogLoader().load(RepositoryFiles.frozenCatalog());
        for (String id : List.of("D01", "D02", "D03", "D05")) {
            JsonNode fields = MAPPER.readTree(RepositoryFiles.path("answers/" + id + ".json").toFile())
                    .at("/cases/0/fields");
            for (FieldDefinition field : catalog.fields()) {
                JsonNode accepted = fields.path(field.id()).path("accept").path(0);
                if (!accepted.isMissingNode()) {
                    assertThat(validator.validate(field, accepted)).as(id + " " + field.id()).isEmpty();
                }
            }
        }
    }

    private static FieldDefinition field(FieldType type) {
        var validation = switch (type) {
            case STRING -> new FieldDefinition.Validation("^[A-Z]+$", null, null);
            case INTEGER, NUMBER -> new FieldDefinition.Validation(null, BigDecimal.ZERO, BigDecimal.valueOf(100));
            default -> null;
        };
        var options = List.of(new FieldDefinition.Option("a", "A"), new FieldDefinition.Option("b", "B"),
                new FieldDefinition.Option("none", "None"));
        return new FieldDefinition("f", "F", "s", type, options, validation, null);
    }
}
