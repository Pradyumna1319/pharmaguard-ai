package com.caseintake.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.caseintake.exception.LlmException;
import com.caseintake.exception.QuotaExhaustedException;
import com.caseintake.model.llm.CallKey;
import com.caseintake.model.llm.LlmRequest;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Talks to a stand-in server on this machine; no test uses the network. */
public class GeminiProviderTest {

    private static final String SUCCESS = """
            {"candidates":[{"finishReason":"STOP","content":{"parts":[{"text":"{\\"ok\\":true}"}]}}]}""";

    private final Deque<Reply> replies = new ArrayDeque<>();
    private final List<String> seenKeys = new ArrayList<>();
    private final List<String> seenPaths = new ArrayList<>();
    private final List<Duration> waits = new ArrayList<>();
    private HttpServer server;

    private record Reply(int status, String body) {
    }

    @BeforeEach
    public void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            seenKeys.add(exchange.getRequestHeaders().getFirst("x-goog-api-key"));
            seenPaths.add(exchange.getRequestURI().toString());
            Reply reply = replies.removeFirst();
            byte[] body = reply.body().getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(reply.status(), body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();
    }

    @AfterEach
    public void stop() {
        server.stop(0);
    }

    @Test
    public void sendsTheKeyInAHeaderOnly() {
        replies.add(new Reply(200, SUCCESS));

        var response = provider().complete(request()).orElseThrow();

        assertThat(response.text()).isEqualTo("{\"ok\":true}");
        assertThat(response.model()).isEqualTo("gemini/m");
        assertThat(seenKeys).containsExactly("secret");
        assertThat(seenPaths).containsExactly("/models/m:generateContent");
        assertThat(response.raw()).doesNotContain("secret");
    }

    @Test
    public void waitsAsLongAsTheServerAsks() {
        replies.add(new Reply(429, """
                {"error":{"message":"slow down","details":[{"retryDelay":"17s"}]}}"""));
        replies.add(new Reply(200, SUCCESS));

        provider().complete(request());

        assertThat(waits).containsExactly(Duration.ofSeconds(17));
    }

    @Test
    public void stopsAtOnceWhenTheDailyQuotaIsGone() {
        replies.add(new Reply(429, """
                {"error":{"message":"quota","details":[{"violations":[{"quotaId":"RequestsPerDayPerModel"}]}]}}"""));

        assertThatThrownBy(() -> provider().complete(request())).isInstanceOf(QuotaExhaustedException.class);
        assertThat(waits).isEmpty();
    }

    @Test
    public void stopsInsteadOfSleepingWhenToldToWaitForHours() {
        replies.add(new Reply(429, """
                {"error":{"message":"slow down","details":[{"retryDelay":"21600s"}]}}"""));

        assertThatThrownBy(() -> provider().complete(request()))
                .isInstanceOf(QuotaExhaustedException.class).hasMessageContaining("360 minutes");
        assertThat(waits).isEmpty();
    }

    @Test
    public void givesUpAfterTheAllowedTries() {
        for (int i = 0; i < 3; i++) {
            replies.add(new Reply(503, "{}"));
        }

        assertThatThrownBy(() -> provider().complete(request()))
                .isInstanceOf(LlmException.class).hasMessageContaining("3 tries");
        assertThat(waits).containsExactly(Duration.ofSeconds(1), Duration.ofSeconds(2));
    }

    @Test
    public void doesNotRetryARefusedRequest() {
        replies.add(new Reply(400, "{\"error\":{\"message\":\"bad schema\"}}"));

        assertThatThrownBy(() -> provider().complete(request())).hasMessageContaining("bad schema");
        assertThat(waits).isEmpty();
    }

    @Test
    public void needsAKey() {
        var keyless = new GeminiProvider(settings(""), waits::add);

        assertThatThrownBy(() -> keyless.complete(request())).hasMessageContaining("No API key");
        assertThat(seenPaths).isEmpty();
    }

    private GeminiProvider provider() {
        return new GeminiProvider(settings("secret"), waits::add);
    }

    private HttpLlmProvider.Settings settings(String key) {
        String url = "http://127.0.0.1:" + server.getAddress().getPort();
        return new HttpLlmProvider.Settings(url, "m", key, Duration.ofSeconds(5), Duration.ZERO, 3,
                Duration.ofSeconds(1));
    }

    private static LlmRequest request() {
        return new LlmRequest(new CallKey("X1", CallKey.Stage.FIND_CASES, 0, 1), "hash", "system", "prompt",
                new ObjectMapper().createObjectNode());
    }
}
