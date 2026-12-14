package com.caseintake.model.result;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;

/** The content of out/duplicates.json. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record DuplicateReport(List<Group> groups) {

    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Group(@JsonProperty("document_ids") List<String> documentIds, String confidence, String reason) {
    }
}
