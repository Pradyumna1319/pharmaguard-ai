package com.caseintake.client;

import com.caseintake.exception.LlmException;
import com.caseintake.model.llm.LlmRequest;
import com.caseintake.model.llm.LlmResponse;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.net.http.HttpRequest;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/** The only class that knows OpenAI's wire format (the Responses API). */
public class OpenAiProvider extends HttpLlmProvider {

    private static final Pattern DAILY_LIMIT = Pattern.compile("per day|\\((?:RPD|TPD)\\)", Pattern.CASE_INSENSITIVE);

    public OpenAiProvider(Settings settings, Pause pause) {
        super(settings, pause);
    }

    @Override
    protected String providerName() {
        return "OpenAI";
    }

    @Override
    protected String endpointPath() {
        return "/responses";
    }

    @Override
    protected void addCredential(HttpRequest.Builder request) {
        request.header("Authorization", "Bearer " + settings.apiKey());
    }

    @Override
    protected JsonNode requestBody(LlmRequest request) {
        // store=false: the report is not kept by the service for later retrieval
        ObjectNode body = mapper.createObjectNode().put("model", settings.model()).put("store", false);
        // requests with the same key and the same opening text are more likely to reuse the cache
        body.put("prompt_cache_key", "case-intake-" + request.key().stage().name().toLowerCase(Locale.ROOT));
        if (settings.temperature() != null) {
            body.put("temperature", settings.temperature());
        }
        if (settings.reasoningEffort() != null && !settings.reasoningEffort().isBlank()) {
            body.putObject("reasoning").put("effort", settings.reasoningEffort());
        }
        ArrayNode input = body.putArray("input");
        input.addObject().put("role", "system").put("content", request.system());
        input.addObject().put("role", "user").put("content", request.prompt());
        ObjectNode format = body.putObject("text").putObject("format")
                .put("type", "json_schema").put("name", "answer").put("strict", true);
        format.set("schema", strict(request.responseSchema().deepCopy()));
        return body;
    }

    /**
     * Strict mode wants every property required and no others allowed, so a property that was optional
     * is made required but nullable.
     */
    public static JsonNode strict(JsonNode node) {
        if (!(node instanceof ObjectNode schema)) {
            return node;
        }
        if (schema.has("items")) {
            strict(schema.get("items"));
        }
        if (!(schema.get("properties") instanceof ObjectNode properties)) {
            return schema;
        }
        List<String> required = new ArrayList<>();
        schema.path("required").forEach(name -> required.add(name.asText()));
        ArrayNode all = schema.putArray("required");
        properties.fieldNames().forEachRemaining(name -> {
            ObjectNode property = (ObjectNode) properties.get(name);
            strict(property);
            if (!required.contains(name)) {
                nullable(property);
            }
            all.add(name);
        });
        schema.put("additionalProperties", false);
        return schema;
    }

    private static void nullable(ObjectNode property) {
        String type = property.path("type").asText();
        property.putArray("type").add(type).add("null");
        if (property.get("enum") instanceof ArrayNode options) {
            options.addNull();
        }
    }

    @Override
    protected LlmResponse parseResponse(String body) {
        JsonNode root = parseJson(body);
        String status = root.path("status").asText("completed");
        if (!status.equals("completed")) {
            throw new LlmException("OpenAI did not finish its answer: "
                    + root.path("incomplete_details").path("reason").asText(status));
        }
        StringBuilder text = new StringBuilder();
        root.path("output").forEach(item -> item.path("content").forEach(part -> {
            if (part.path("type").asText().equals("refusal")) {
                throw new LlmException("OpenAI refused to answer");
            }
            if (part.path("type").asText().equals("output_text")) {
                text.append(part.path("text").asText());
            }
        }));
        return new LlmResponse("openai/" + settings.model(), text.toString(), body);
    }

    /** Spent credit has its own code; a daily limit looks like any rate limit except for its wording. */
    @Override
    protected boolean isQuotaExhausted(JsonNode error) {
        return error.path("code").asText().equals("insufficient_quota")
                || DAILY_LIMIT.matcher(error.path("message").asText()).find();
    }
}
