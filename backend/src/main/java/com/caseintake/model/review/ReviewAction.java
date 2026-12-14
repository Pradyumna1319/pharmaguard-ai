package com.caseintake.model.review;

import com.fasterxml.jackson.annotation.JsonProperty;

/** What a reviewer can do with a field. RESET removes an earlier decision. */
public enum ReviewAction {
    @JsonProperty("accept") ACCEPT,
    @JsonProperty("reject") REJECT,
    @JsonProperty("edit") EDIT,
    @JsonProperty("reset") RESET
}
