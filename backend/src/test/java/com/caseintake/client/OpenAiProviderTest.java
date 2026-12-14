package com.caseintake.client;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

public class OpenAiProviderTest {

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "insufficient_quota  | You exceeded your current quota                      | true",
            "rate_limit_exceeded | Rate limit reached on requests per day (RPD): 200    | true",
            "rate_limit_exceeded | Rate limit reached on tokens per day (TPD)           | true",
            "rate_limit_exceeded | Rate limit reached on tokens per minute (TPM): 90000 | false"
    })
    public void tellsASpentAllowanceFromABriefLimit(String code, String message, boolean spent) {
        var error = new ObjectMapper().createObjectNode().put("code", code).put("message", message);
        var provider = new OpenAiProvider(new HttpLlmProvider.Settings("http://unused", "m", "k",
                Duration.ofSeconds(1), Duration.ZERO, 1, Duration.ZERO), duration -> { });

        assertThat(provider.isQuotaExhausted(error)).isEqualTo(spent);
    }

    @Test
    public void makesOptionalPropertiesRequiredButNullable() throws IOException {
        JsonNode schema = new ObjectMapper().readTree("""
                {"type":"object","required":["a"],"properties":{
                  "a":{"type":"string"},
                  "b":{"type":"string","enum":["x"]},
                  "c":{"type":"array","items":{"type":"object","properties":{"d":{"type":"number"}}}}}}""");

        JsonNode strict = OpenAiProvider.strict(schema);

        assertThat(strict.path("required")).extracting(JsonNode::asText).containsExactly("a", "b", "c");
        assertThat(strict.path("additionalProperties").asBoolean(true)).isFalse();
        assertThat(strict.at("/properties/a/type").asText()).isEqualTo("string");
        assertThat(strict.at("/properties/b/type").toString()).isEqualTo("[\"string\",\"null\"]");
        assertThat(strict.at("/properties/b/enum").toString()).isEqualTo("[\"x\",null]");
        assertThat(strict.at("/properties/c/items/required/0").asText()).isEqualTo("d");
    }
}
