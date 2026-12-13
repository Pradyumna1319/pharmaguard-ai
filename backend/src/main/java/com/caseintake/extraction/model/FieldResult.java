package com.caseintake.extraction.model;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.List;

/** One field of one case. The constructor refuses combinations the output schema or our rules forbid. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record FieldResult(
        FieldStatus status,
        JsonNode value,
        Confidence confidence,
        List<Provenance> provenance,
        String note) {

    public FieldResult {
        if (status == null) {
            throw new IllegalArgumentException("status is required");
        }
        provenance = provenance == null || provenance.isEmpty() ? null : List.copyOf(provenance);
        if (status == FieldStatus.EXTRACTED) {
            if (value == null || value.isNull() || confidence == null || provenance == null) {
                throw new IllegalArgumentException("extracted needs a value, a confidence and provenance");
            }
        } else if (value != null || confidence != null) {
            throw new IllegalArgumentException(status + " must not carry a value or a confidence");
        }
        if (status == FieldStatus.UNKNOWN && provenance != null) {
            throw new IllegalArgumentException("unknown must not carry provenance");
        }
    }

    public static FieldResult extracted(JsonNode value, Confidence confidence, List<Provenance> provenance, String note) {
        return new FieldResult(FieldStatus.EXTRACTED, value, confidence, provenance, note);
    }

    public static FieldResult unknown(String note) {
        return new FieldResult(FieldStatus.UNKNOWN, null, null, null, note);
    }

    /** Provenance here holds one quote per competing value, so a reviewer can see both. */
    public static FieldResult conflict(List<Provenance> candidates, String note) {
        return new FieldResult(FieldStatus.CONFLICT, null, null, candidates, note);
    }
}
