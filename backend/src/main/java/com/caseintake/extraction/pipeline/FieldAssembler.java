package com.caseintake.extraction.pipeline;

import com.caseintake.catalog.FieldDefinition;
import com.caseintake.catalog.FieldType;
import com.caseintake.document.SourceDocument;
import com.caseintake.extraction.model.Confidence;
import com.caseintake.extraction.model.FieldResult;
import com.caseintake.extraction.model.Provenance;
import com.caseintake.extraction.provenance.QuoteLocator;
import com.caseintake.extraction.validation.DateMention;
import com.caseintake.extraction.validation.NumberMention;
import com.caseintake.extraction.validation.ValueValidator;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.LongNode;
import com.fasterxml.jackson.databind.node.TextNode;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.stereotype.Component;

/** Turns one untrusted model answer into a checked field result. */
@Component
class FieldAssembler {

    private final ValueValidator validator;
    private final QuoteLocator locator;

    FieldAssembler(ValueValidator validator, QuoteLocator locator) {
        this.validator = validator;
        this.locator = locator;
    }

    /** True when the answer is usable except that none of its quotes is in the document. */
    boolean needsBetterQuote(SourceDocument document, FieldDefinition field, ModelAnswers.Answer answer) {
        if (answer == null || !locate(document, answer).isEmpty()) {
            return false;
        }
        return switch (status(answer)) {
            case "extracted" -> validator.validate(field, answer.value()).isEmpty();
            case "conflict" -> true;
            default -> false;
        };
    }

    FieldResult assemble(SourceDocument document, FieldDefinition field, ModelAnswers.Answer answer) {
        if (answer == null) {
            return FieldResult.unknown("No answer is recorded for this field.");
        }
        String note = answer.note() == null || answer.note().isBlank() ? null : answer.note().strip();
        return switch (status(answer)) {
            case "conflict" -> conflict(document, answer, note);
            case "extracted" -> extracted(document, field, answer, note);
            default -> FieldResult.unknown(note);
        };
    }

    private FieldResult conflict(SourceDocument document, ModelAnswers.Answer answer, String note) {
        List<Provenance> candidates = locate(document, answer);
        if (candidates.size() < 2) {
            note = join(note, "Not every competing value could be located; read the document.");
        }
        return FieldResult.conflict(candidates, note);
    }

    private FieldResult extracted(SourceDocument document, FieldDefinition field, ModelAnswers.Answer answer,
                                  String note) {
        Optional<String> problem = validator.validate(field, answer.value());
        if (problem.isPresent()) {
            return FieldResult.unknown(join(note, "Rejected the model's value: " + problem.get() + "."));
        }
        List<QuoteLocator.Match> matches = matches(document, answer);
        if (matches.isEmpty()) {
            return FieldResult.unknown(join(note, "No supporting quote was found in the document."));
        }
        Confidence confidence = confidence(answer.confidence());
        if (answer.derived()) {
            confidence = confidence.atMost(Confidence.MEDIUM);
        }
        // the brief: a date worked out from a relative time is never high, whatever the model claims
        if (field.type() == FieldType.DATE && !writtenIn(matches, answer.value().asText())) {
            confidence = confidence.atMost(Confidence.MEDIUM);
            note = join(note, "The date is not written in the quoted text, so it was worked out.");
        }
        boolean numeric = field.type() == FieldType.INTEGER || field.type() == FieldType.NUMBER;
        if (numeric && !writtenIn(matches, answer.value().decimalValue())) {
            confidence = confidence.atMost(Confidence.MEDIUM);
            note = join(note, "The number is not written in the quoted text, so it was converted or worked out.");
        }
        // one quote with a certain position is enough; otherwise the highlight may be in the wrong place
        if (matches.stream().allMatch(QuoteLocator.Match::ambiguous)) {
            confidence = confidence.atMost(Confidence.MEDIUM);
            note = join(note, "The quote occurs more than once; check that the highlighted place is the right one.");
        }
        return FieldResult.extracted(tidy(field.type(), answer.value()), confidence, provenanceOf(matches), note);
    }

    private static boolean writtenIn(List<QuoteLocator.Match> matches, String date) {
        LocalDate value = LocalDate.parse(date);
        return matches.stream().anyMatch(match -> DateMention.writes(match.provenance().quote(), value));
    }

    private static boolean writtenIn(List<QuoteLocator.Match> matches, BigDecimal number) {
        return matches.stream().anyMatch(match -> NumberMention.writes(match.provenance().quote(), number));
    }

    private List<Provenance> locate(SourceDocument document, ModelAnswers.Answer answer) {
        return provenanceOf(matches(document, answer));
    }

    private static List<Provenance> provenanceOf(List<QuoteLocator.Match> matches) {
        return matches.stream().map(QuoteLocator.Match::provenance).distinct().toList();
    }

    private List<QuoteLocator.Match> matches(SourceDocument document, ModelAnswers.Answer answer) {
        if (answer.quotes() == null) {
            return List.of();
        }
        return answer.quotes().stream()
                .filter(Objects::nonNull)
                .flatMap(quote -> locator.locate(document.text(), quote.quote(), quote.context()).stream())
                .toList();
    }

    private static String status(ModelAnswers.Answer answer) {
        return answer.status() == null ? "unknown" : answer.status().toLowerCase(Locale.ROOT);
    }

    /** A missing or unrecognised confidence counts as the weakest one. */
    private static Confidence confidence(String text) {
        return Stream.of(Confidence.values())
                .filter(level -> level.name().equalsIgnoreCase(text))
                .findFirst()
                .orElse(Confidence.LOW);
    }

    /** Writes 500.0 as 500 and trims text, without changing what the value means. */
    private static JsonNode tidy(FieldType type, JsonNode value) {
        if (type == FieldType.INTEGER || type == FieldType.NUMBER) {
            BigDecimal number = value.decimalValue().stripTrailingZeros();
            return number.scale() <= 0 ? LongNode.valueOf(number.longValueExact()) : value;
        }
        return value.isTextual() ? TextNode.valueOf(value.asText().strip()) : value;
    }

    private static String join(String first, String second) {
        return Stream.of(first, second).filter(Objects::nonNull).collect(Collectors.joining(" "));
    }
}
