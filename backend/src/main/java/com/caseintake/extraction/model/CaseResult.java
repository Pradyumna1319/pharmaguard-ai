package com.caseintake.extraction.model;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.LinkedHashMap;

/** Fields keep catalog order, so the same input always produces the same file. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record CaseResult(
        @JsonProperty("case_index") int caseIndex,
        String label,
        LinkedHashMap<String, FieldResult> fields) {
}
