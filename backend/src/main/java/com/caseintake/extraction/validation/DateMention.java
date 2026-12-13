package com.caseintake.extraction.validation;

import java.time.LocalDate;
import java.time.Month;
import java.time.format.TextStyle;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Whether a text writes out a date, as opposed to merely implying it ("the same evening", "three days
 * earlier"). A date that is not written was calculated, and a calculated date is never certain. The year
 * may be missing from the text. When in doubt the answer is no, which only lowers a confidence.
 */
public final class DateMention {

    private DateMention() {
    }

    public static boolean writes(String text, LocalDate date) {
        int day = date.getDayOfMonth();
        Month month = date.getMonth();
        String name = month.getDisplayName(TextStyle.FULL, Locale.ENGLISH);
        // "April", "Apr" or "Sept"
        String monthName = name.substring(0, 3) + "(?:" + name.substring(3) + "|t)?\\.?";
        String dayNumber = "(?<!\\d)0?" + day + "(?:st|nd|rd|th)?(?!\\d)";
        String monthNumber = "0?" + month.getValue();
        String separator = "\\s*[./-]\\s*";

        return Pattern.compile(String.join("|",
                date.toString(),
                dayNumber + "(?:\\s+of)?[\\s-]+" + monthName,
                monthName + "\\s+(?:the\\s+)?" + dayNumber,
                // day first or month first, as the document's country writes it
                "(?<!\\d)0?" + day + separator + monthNumber + "(?!\\d)",
                "(?<!\\d)" + monthNumber + separator + "0?" + day + "(?!\\d)"),
                Pattern.CASE_INSENSITIVE).matcher(text).find();
    }
}
