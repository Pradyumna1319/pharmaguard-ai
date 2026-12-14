package com.caseintake.model.catalog;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public record FieldCatalog(
        @JsonProperty("catalog_version") String version,
        List<Section> sections,
        List<FieldDefinition> fields) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Section(String id, String label) {
    }
}
