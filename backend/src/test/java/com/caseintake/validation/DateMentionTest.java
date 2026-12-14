package com.caseintake.validation;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

public class DateMentionTest {

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "started on 4 March 2026             | true",
            "Date: Fri, 4 Mar 2026 16:42         | true",
            "on March 4th, 2026                  | true",
            "the 4th of March                    | true",
            "Treatment started: 04/03/2026       | true",
            "Report completed: 03/04/2026        | true",
            "seen on 04.03.2026                  | true",
            "recorded 2026-03-04                 | true",
            "took the first capsule that evening | false",
            "for three days                      | false",
            "within the first 24 hours of life   | false",
            "on 14 March 2026                    | false",
            "in March 2026                       | false",
            "4 weeks before March                | false"
    })
    public void tellsAWrittenDateFromAnImpliedOne(String text, boolean written) {
        assertThat(DateMention.writes(text, LocalDate.of(2026, 3, 4))).isEqualTo(written);
    }
}
