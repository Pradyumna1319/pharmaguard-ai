package com.caseintake.model.result;

import com.fasterxml.jackson.annotation.JsonProperty;

public enum FieldStatus {
    @JsonProperty("extracted") EXTRACTED,
    @JsonProperty("unknown") UNKNOWN,
    @JsonProperty("conflict") CONFLICT
}
