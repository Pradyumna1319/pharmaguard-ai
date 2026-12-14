package com.caseintake.model.llm;

import com.fasterxml.jackson.databind.JsonNode;

public record LlmRequest(CallKey key, String documentSha256, String system, String prompt, JsonNode responseSchema) {
}
