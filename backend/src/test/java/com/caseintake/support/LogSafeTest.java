package com.caseintake.support;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class LogSafeTest {

    @Test
    void masksKeysTokensAndAddresses() {
        String cleaned = LogSafe.text("Incorrect API key: sk-proj-abc***xyz9, Bearer abc.def, "
                + "AIzaSyExample12345, mail jane@example.com\nnext line");

        assertThat(cleaned).doesNotContain("abc").doesNotContain("xyz9").doesNotContain("SyExample")
                .doesNotContain("jane@").doesNotContain("\n").contains("Incorrect API key: ***");
    }

    @Test
    void keepsOrdinaryMessagesAndLimitsLongOnes() {
        assertThat(LogSafe.text("HTTP 503: the model is busy")).isEqualTo("HTTP 503: the model is busy");
        assertThat(LogSafe.text("word ".repeat(100))).hasSize(203);
    }
}
