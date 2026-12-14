package com.caseintake.model.llm;

/**
 * @param model provider and model as "provider/model"
 * @param text  the model's answer, expected to be JSON
 * @param raw   the provider's full response body, kept for the record
 */
public record LlmResponse(String model, String text, String raw) {
}
