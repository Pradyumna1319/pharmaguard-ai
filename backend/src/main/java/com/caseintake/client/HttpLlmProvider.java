package com.caseintake.client;

import com.caseintake.exception.LlmException;
import com.caseintake.exception.QuotaExhaustedException;
import com.caseintake.model.llm.LlmRequest;
import com.caseintake.model.llm.LlmResponse;
import com.caseintake.util.LogSanitizer;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Optional;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** What every provider shares: one request at a time, spaced out and retried. Subclasses own the wire format. */
public abstract class HttpLlmProvider implements LlmProvider {

    /** How to reach the service and how hard to try. */
    public record Settings(String baseUrl, String model, String apiKey, Duration timeout,
                           Duration minInterval, int maxTries, Duration firstBackoff,
                           Double temperature, String reasoningEffort) {

        /** Leaves temperature and reasoning effort to the provider's defaults. */
        public Settings(String baseUrl, String model, String apiKey, Duration timeout,
                        Duration minInterval, int maxTries, Duration firstBackoff) {
            this(baseUrl, model, apiKey, timeout, minInterval, maxTries, firstBackoff, null, null);
        }
    }

    /** Waiting is injected so that tests do not sleep. */
    @FunctionalInterface
    public interface Pause {
        void pause(Duration duration) throws InterruptedException;
    }

    private static final Logger LOG = LoggerFactory.getLogger(HttpLlmProvider.class);
    private static final Set<Integer> TRANSIENT = Set.of(429, 500, 502, 503, 504);
    private static final int TOO_MANY_REQUESTS = 429;
    /** A per-minute limit clears within this. A longer wait means a daily allowance is spent. */
    private static final Duration LONGEST_WAIT = Duration.ofMinutes(2);

    protected final Settings settings;
    protected final ObjectMapper mapper = new ObjectMapper();
    private final Pause pause;
    private final HttpClient client = HttpClient.newHttpClient();
    private long lastSent;

    protected HttpLlmProvider(Settings settings, Pause pause) {
        this.settings = settings;
        this.pause = pause;
    }

    /** The service's name, used in messages and recorded with each answer. */
    protected abstract String providerName();

    protected abstract String endpointPath();

    /** Adds the credential header. Keys never go into the URL or the body. */
    protected abstract void addCredential(HttpRequest.Builder request);

    protected abstract JsonNode requestBody(LlmRequest request);

    protected abstract LlmResponse parseResponse(String body);

    /** Whether a 429 means the allowance is used up, so that waiting is pointless. */
    protected abstract boolean isQuotaExhausted(JsonNode error);

    /** How long the service asks us to wait. */
    protected Optional<Duration> retryDelay(HttpResponse<String> response, JsonNode error) {
        return response.headers().firstValue("retry-after")
                .filter(text -> text.matches("\\d+"))
                .map(text -> Duration.ofSeconds(Long.parseLong(text)));
    }

    @Override
    public Optional<LlmResponse> complete(LlmRequest request) {
        // checked here, not at startup, so a rerun answered entirely from recordings needs no key
        if (settings.apiKey() == null || settings.apiKey().isBlank()) {
            throw new LlmException("No API key for " + providerName() + ": set its environment variable, or run replay");
        }
        String body = requestBody(request).toString();
        Duration backoff = settings.firstBackoff();
        for (int attempt = 1; ; attempt++) {
            Duration wait = backoff;
            String failure;
            try {
                long started = System.nanoTime();
                HttpResponse<String> response = send(body);
                LOG.info("{} {} answered HTTP {} in {} ms (sent {} chars, received {})", providerName(),
                        request.key().fileStem() + " of " + request.key().documentId(), response.statusCode(),
                        Duration.ofNanos(System.nanoTime() - started).toMillis(), body.length(),
                        response.body().length());
                if (response.statusCode() == 200) {
                    return Optional.of(parseResponse(response.body()));
                }
                JsonNode error = parseJson(response.body()).path("error");
                // the service's own words may repeat part of a key or of the request
                failure = "HTTP " + response.statusCode() + ": " + LogSanitizer.sanitize(error.path("message").asText("no message"));
                if (!TRANSIENT.contains(response.statusCode())) {
                    throw new LlmException(providerName() + " refused the request, " + failure);
                }
                if (response.statusCode() == TOO_MANY_REQUESTS) {
                    if (isQuotaExhausted(error)) {
                        throw new QuotaExhaustedException(providerName() + " quota is used up, " + failure);
                    }
                    wait = retryDelay(response, error).orElse(backoff);
                    if (wait.compareTo(LONGEST_WAIT) > 0) {
                        throw new QuotaExhaustedException(providerName() + " asks to wait " + wait.toMinutes()
                                + " minutes, " + failure);
                    }
                }
            } catch (IOException e) {
                failure = "network error: " + e.getClass().getSimpleName() + " " + LogSanitizer.sanitize(e.getMessage());
            }
            if (attempt >= settings.maxTries()) {
                throw new LlmException(providerName() + " failed after " + attempt + " tries, " + failure);
            }
            LOG.warn("{} call failed ({}), trying again in {} s", providerName(), failure, wait.toSeconds());
            sleep(wait);
            backoff = backoff.multipliedBy(2);
        }
    }

    private HttpResponse<String> send(String body) throws IOException {
        long sinceLast = System.nanoTime() - lastSent;
        if (lastSent != 0 && sinceLast < settings.minInterval().toNanos()) {
            sleep(settings.minInterval().minusNanos(sinceLast));
        }
        lastSent = System.nanoTime();
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(settings.baseUrl() + endpointPath()))
                .timeout(settings.timeout())
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body));
        addCredential(request);
        try {
            return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new LlmException("Interrupted while calling " + providerName(), e);
        }
    }

    protected JsonNode parseJson(String body) {
        try {
            return mapper.readTree(body);
        } catch (IOException e) {
            return mapper.createObjectNode();
        }
    }

    private void sleep(Duration duration) {
        try {
            pause.pause(duration);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new LlmException("Interrupted while waiting", e);
        }
    }
}
