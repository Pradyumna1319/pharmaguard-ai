package com.caseintake.extraction.validation;

import java.math.BigDecimal;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Whether a text writes out a number in digits. A number that is not written was converted or
 * calculated (from another unit, a year of birth, words), so it is never certain. When in doubt the
 * answer is no, which only lowers a confidence.
 */
public final class NumberMention {

    private static final Pattern NUMBER = Pattern.compile("\\d+(?:[.,]\\d+)*");
    private static final Pattern THOUSANDS = Pattern.compile("\\d{1,3}(?:,\\d{3})+(?:\\.\\d+)?");

    private NumberMention() {
    }

    public static boolean writes(String text, BigDecimal number) {
        Matcher found = NUMBER.matcher(text);
        while (found.find()) {
            if (matches(found.group(), number)) {
                return true;
            }
        }
        return false;
    }

    /** "1,240" is a thousand and more; "2,5" is how much of Europe writes two and a half. */
    private static boolean matches(String written, BigDecimal number) {
        String plain = THOUSANDS.matcher(written).matches() ? written.replace(",", "") : written.replace(',', '.');
        try {
            return new BigDecimal(plain).compareTo(number) == 0;
        } catch (NumberFormatException e) {
            // something like a version or a date: 12.01.2026
            return false;
        }
    }
}
