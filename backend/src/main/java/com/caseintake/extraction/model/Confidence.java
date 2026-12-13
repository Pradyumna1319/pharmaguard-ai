package com.caseintake.extraction.model;

import com.fasterxml.jackson.annotation.JsonProperty;

/** Declared from weakest to strongest, so that code can only ever lower a confidence. */
public enum Confidence {
    @JsonProperty("low") LOW,
    @JsonProperty("medium") MEDIUM,
    @JsonProperty("high") HIGH;

    public Confidence atMost(Confidence limit) {
        return compareTo(limit) <= 0 ? this : limit;
    }
}
