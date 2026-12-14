package com.caseintake.extraction.provenance;

import com.caseintake.extraction.model.Provenance;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Component;

/**
 * Finds a model's quote in the document and calculates its position, because positions reported by a
 * model cannot be trusted. Only letter case and runs of whitespace may differ; there is no fuzzy
 * matching. All positions are code points, as the output schema requires, not Java char indexes.
 */
@Component
public class QuoteLocator {

    /** The checker rejects shorter quotes; they are too small to be evidence. */
    private static final int MINIMUM_LENGTH = 3;

    /**
     * @param ambiguous the quote occurs more than once and the context did not single one out
     */
    public record Match(Provenance provenance, boolean ambiguous) {
    }

    /**
     * @param context text surrounding the quote. It chooses between repeats, and stands in for a quote
     *                that is too short to be evidence on its own, such as a unit; may be null
     */
    public Optional<Match> locate(String text, String quote, String context) {
        if (quote == null) {
            return Optional.empty();
        }
        int[] original = text.codePoints().toArray();
        NormalisedText document = NormalisedText.of(original);
        int[] wanted = normalise(quote);
        if (lengthWithoutTrailingDots(wanted) < MINIMUM_LENGTH) {
            return useContextAsQuote(text, wanted, context);
        }

        List<Span> found = occurrences(original, document, wanted);
        if (found.isEmpty()) {
            return Optional.empty();
        }
        List<Span> preferred = found.size() > 1 ? occurrencesInside(found, original, document, context) : found;
        List<Span> candidates = preferred.isEmpty() ? found : preferred;
        Span span = candidates.get(0);
        String exact = new String(original, span.start(), span.end() - span.start());
        return Optional.of(new Match(new Provenance(exact, span.start(), span.end()), candidates.size() > 1));
    }

    /** The surrounding text as evidence, but only if it is in the document and contains the quote. */
    private Optional<Match> useContextAsQuote(String text, int[] shortQuote, String context) {
        if (context == null || shortQuote.length == 0) {
            return Optional.empty();
        }
        int[] around = context.codePoints().toArray();
        if (lengthWithoutTrailingDots(normalise(context)) < MINIMUM_LENGTH
                || occurrences(around, NormalisedText.of(around), shortQuote).isEmpty()) {
            return Optional.empty();
        }
        return locate(text, context, null);
    }

    /** The occurrences that lie inside an occurrence of the context. */
    private List<Span> occurrencesInside(List<Span> found, int[] original, NormalisedText document, String context) {
        if (context == null || context.isBlank()) {
            return List.of();
        }
        List<Span> surroundings = occurrences(original, document, normalise(context));
        return found.stream()
                .filter(span -> surroundings.stream()
                        .anyMatch(area -> area.start() <= span.start() && span.end() <= area.end()))
                .toList();
    }

    private static int[] normalise(String text) {
        return NormalisedText.of(text.strip().codePoints().toArray()).codePoints();
    }

    private List<Span> occurrences(int[] original, NormalisedText document, int[] wanted) {
        List<Span> spans = new ArrayList<>();
        int[] haystack = document.codePoints();
        for (int at = 0; at + wanted.length <= haystack.length; at++) {
            if (!Arrays.equals(haystack, at, at + wanted.length, wanted, 0, wanted.length)) {
                continue;
            }
            int start = document.positions()[at];
            int end = document.positions()[at + wanted.length - 1] + 1;
            // "male" must not be found inside "female"
            if (!splitsWord(original, start) && !splitsWord(original, end)) {
                spans.add(new Span(start, end));
            }
        }
        return spans;
    }

    private static boolean splitsWord(int[] text, int boundary) {
        return boundary > 0 && boundary < text.length
                && Character.isLetterOrDigit(text[boundary - 1])
                && Character.isLetterOrDigit(text[boundary]);
    }

    private static int lengthWithoutTrailingDots(int[] codePoints) {
        int length = codePoints.length;
        while (length > 0 && codePoints[length - 1] == '.') {
            length--;
        }
        return length;
    }

    private record Span(int start, int end) {
    }

    /** Lower-cased text with each whitespace run as one space, remembering where each point came from. */
    private record NormalisedText(int[] codePoints, int[] positions) {

        /** The substitutions tools/check.py makes: one character for one, so positions do not move. */
        private static int toPlainCharacter(int codePoint) {
            return switch (codePoint) {
                case '\u2013', '\u2014' -> '-';
                case '\u2019' -> '\'';
                default -> codePoint;
            };
        }

        static NormalisedText of(int[] original) {
            int[] folded = new int[original.length];
            int[] positions = new int[original.length];
            int size = 0;
            for (int i = 0; i < original.length; i++) {
                boolean space = Character.isWhitespace(original[i]) || Character.isSpaceChar(original[i]);
                if (space && size > 0 && folded[size - 1] == ' ') {
                    continue;
                }
                folded[size] = space ? ' ' : Character.toLowerCase(toPlainCharacter(original[i]));
                positions[size++] = i;
            }
            return new NormalisedText(Arrays.copyOf(folded, size), Arrays.copyOf(positions, size));
        }
    }
}
