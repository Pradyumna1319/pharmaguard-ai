package com.caseintake.model.review;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.JsonNode;

/**
 * A reviewer's decision, kept beside the model's result and never written into it.
 *
 * @param value the reviewer's value, only for an edit
 * @param basis fingerprint of the model result the decision was made on
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record Review(ReviewAction action, JsonNode value, String basis) {
}
