package com.caseintake.extraction.model;

import com.fasterxml.jackson.annotation.JsonInclude;

/** A quote and its position in code points: start inclusive, end exclusive. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record Provenance(String quote, int start, int end, Integer page) {

    public Provenance(String quote, int start, int end) {
        this(quote, start, end, null);
    }
}
