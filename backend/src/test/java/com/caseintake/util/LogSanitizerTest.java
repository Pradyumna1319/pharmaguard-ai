package com.caseintake.util;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

public class LogSanitizerTest {

    @Test
    public void masksKeysTokensAndAddresses() {
        String cleaned = LogSanitizer.sanitize("Incorrect API key: sk-proj-abc***xyz9, Bearer abc.def, "
                + "AIzaSyExample12345, mail jane@example.com\nnext line");

        assertThat(cleaned).doesNotContain("abc").doesNotContain("xyz9").doesNotContain("SyExample")
                .doesNotContain("jane@").doesNotContain("\n").contains("Incorrect API key: ***");
    }

    @Test
    public void keepsOrdinaryMessagesAndLimitsLongOnes() {
        assertThat(LogSanitizer.sanitize("HTTP 503: the model is busy")).isEqualTo("HTTP 503: the model is busy");
        assertThat(LogSanitizer.sanitize("word ".repeat(100))).hasSize(203);
    }
}
