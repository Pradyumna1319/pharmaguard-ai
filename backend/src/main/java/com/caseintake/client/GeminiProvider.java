package com.caseintake.client;

import com.caseintake.exception.LlmException;
import com.caseintake.model.llm.LlmRequest;
import com.caseintake.model.llm.LlmResponse;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Optional;

/** The only class that knows Gemini's wire format. */
public class GeminiProvider extends HttpLlmProvider {

    public GeminiProvider(Settings settings, Pause pause) {
        super(settings, pause);
    }

    @Override
    protected String providerName() {
        return "Gemini";
    }

    @Override
    protected String endpointPath() {
        return "/models/" + settings.model() + ":generateContent";
    }

    @Override
    protected void addCredential(HttpRequest.Builder request) {
        request.header("x-goog-api-key", settings.apiKey());
    }

    @Override
    protected JsonNode requestBody(LlmRequest request) {
        ObjectNode body = mapper.createObjectNode();
        body.putObject("systemInstruction").putArray("parts").addObject().put("text", request.system());
        ObjectNode content = body.putArray("contents").addObject().put("role", "user");
        content.putArray("parts").addObject().put("text", request.prompt());
        ObjectNode config = body.putObject("generationConfig").put("responseMimeType", "application/json");
        config.set("responseJsonSchema", request.responseSchema());
        return body;
    }

    @Override
    protected LlmResponse parseResponse(String body) {
        JsonNode root = parseJson(body);
        JsonNode candidate = root.path("candidates").path(0);
        if (candidate.isMissingNode()) {
            throw new LlmException("Gemini returned no answer: "
                    + root.path("promptFeedback").path("blockReason").asText("no reason given"));
        }
        String finish = candidate.path("finishReason").asText("STOP");
        if (!finish.equals("STOP")) {
            throw new LlmException("Gemini did not finish its answer: " + finish);
        }
        StringBuilder text = new StringBuilder();
        candidate.path("content").path("parts").forEach(part -> {
            if (!part.path("thought").asBoolean()) {
                text.append(part.path("text").asText());
            }
        });
        return new LlmResponse("gemini/" + settings.model(), text.toString(), body);
    }

    @Override
    protected boolean isQuotaExhausted(JsonNode error) {
        return error.path("details").findValuesAsText("quotaId").stream().anyMatch(id -> id.contains("PerDay"));
    }

    /** Gemini states the delay in the error body, as for example "17s". */
    @Override
    protected Optional<Duration> retryDelay(HttpResponse<String> response, JsonNode error) {
        return error.path("details").findValuesAsText("retryDelay").stream()
                .filter(text -> text.matches("\\d+(\\.\\d+)?s"))
                .map(text -> Duration.ofMillis(
                        (long) (Double.parseDouble(text.substring(0, text.length() - 1)) * 1000)))
                .findFirst();
    }
}
