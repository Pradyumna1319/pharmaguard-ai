package com.caseintake.extraction.model;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;

/** The content of one output file in out/. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record DocumentResult(
        @JsonProperty("document_id") String documentId,
        @JsonProperty("catalog_version") String catalogVersion,
        String model,
        List<String> flags,
        List<CaseResult> cases) {
}
