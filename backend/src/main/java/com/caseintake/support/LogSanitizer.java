package com.caseintake.support;

import java.util.regex.Pattern;

/**
 * Cleans text that came from outside before it is logged. The logs of this program carry ids, counts,
 * timings and reasons only; document text, extracted values, patient labels and keys are never passed
 * to a logger. This is the second line of defence for messages written by someone else.
 */
public final class LogSanitizer {

    private static final int LIMIT = 200;

    private static final Pattern SECRETS = Pattern.compile(
            "(sk-[A-Za-z0-9_\\-*.]{4,}|AIza[A-Za-z0-9_\\-*]{4,}|AQ\\.[A-Za-z0-9_\\-*.]{4,}"
                    + "|(?i:bearer)\\s+\\S+|[A-Za-z0-9._%+\\-]+@[A-Za-z0-9.\\-]+\\.[A-Za-z]{2,}"
                    + "|[A-Za-z0-9_\\-]{32,})");

    private LogSanitizer() {
    }

    /** Masks anything shaped like a key, token or email address, keeps one line, and limits the length. */
    public static String sanitize(String raw) {
        if (raw == null) {
            return "";
        }
        String clean = SECRETS.matcher(raw.replaceAll("\\s+", " ")).replaceAll("***");
        return clean.length() <= LIMIT ? clean : clean.substring(0, LIMIT) + "...";
    }
}
