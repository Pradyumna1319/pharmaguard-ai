package com.caseintake.model.catalog;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.math.BigDecimal;
import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public record FieldDefinition(
        String id,
        String label,
        String section,
        FieldType type,
        List<Option> options,
        Validation validation,
        String guidance) {

    public FieldDefinition {
        options = options == null ? List.of() : List.copyOf(options);
        validation = validation == null ? new Validation(null, null, null) : validation;
    }

    public boolean hasOption(String code) {
        return options.stream().anyMatch(option -> option.code().equals(code));
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Option(String code, String label) {
    }

    /** Unlike the other records, an unrecognised key here is an error: a rule must never be ignored. */
    @JsonIgnoreProperties(ignoreUnknown = false)
    public record Validation(String pattern, BigDecimal min, BigDecimal max) {
    }
}
