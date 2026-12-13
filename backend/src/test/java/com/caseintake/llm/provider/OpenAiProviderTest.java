package com.caseintake.llm.provider;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import org.junit.jupiter.api.Test;

class OpenAiProviderTest {

    @Test
    void makesOptionalPropertiesRequiredButNullable() throws IOException {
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
