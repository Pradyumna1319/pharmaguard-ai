package com.caseintake.model.catalog;

import com.fasterxml.jackson.annotation.JsonProperty;

/** The value types a catalog field may use. Code branches on these, never on field ids. */
public enum FieldType {
    @JsonProperty("string") STRING,
    @JsonProperty("integer") INTEGER,
    @JsonProperty("number") NUMBER,
    @JsonProperty("date") DATE,
    @JsonProperty("coded") CODED,
    @JsonProperty("coded_multi") CODED_MULTI,
    @JsonProperty("string_list") STRING_LIST
}
