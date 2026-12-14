package com.caseintake.validation;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

public class NumberMentionTest {

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "a 54-year-old woman        | 54    | true",
            "digoxin 0.25 mg            | 0.25  | true",
            "BISOPROLOL 2,5 MG          | 2.5   | true",
            "ALT 1,240 U/L              | 1240  | true",
            "amoxicillin 500mg          | 500   | true",
            "DIGOXIN 250 MCG            | 0.25  | false",
            "born in 1953               | 72    | false",
            "a boy delivered on Tuesday | 0     | false",
            "fifty-four years old       | 54    | false",
            "seen on 12.01.2026         | 12    | false"
    })
    public void tellsAWrittenNumberFromAWorkedOutOne(String text, BigDecimal number, boolean written) {
        assertThat(NumberMention.writes(text, number)).isEqualTo(written);
    }
}
