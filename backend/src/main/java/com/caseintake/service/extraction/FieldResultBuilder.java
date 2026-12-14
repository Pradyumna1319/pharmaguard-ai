package com.caseintake.service.extraction;

import com.caseintake.dto.ModelAnswers;
import com.caseintake.model.catalog.FieldDefinition;
import com.caseintake.model.catalog.FieldType;
import com.caseintake.model.document.SourceDocument;
import com.caseintake.model.result.Confidence;
import com.caseintake.model.result.FieldResult;
import com.caseintake.model.result.Provenance;
import com.caseintake.validation.DateMention;
import com.caseintake.validation.NumberMention;
import com.caseintake.validation.QuoteLocator;
import com.caseintake.validation.ValueValidator;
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
public class FieldResultBuilder {

    private final ValueValidator validator;
    private final QuoteLocator locator;

    public FieldResultBuilder(ValueValidator validator, QuoteLocator locator) {
        this.validator = validator;
        this.locator = locator;
    }

    /** True when the answer is usable except that none of its quotes is in the document. */
    public boolean needsBetterQuote(SourceDocument document, FieldDefinition field, ModelAnswers.Answer answer) {
        if (answer == null || !quotedPassages(document, answer).isEmpty()) {
            return false;
        }
        return switch (statusOf(answer)) {
            case "extracted" -> validator.validate(field, answer.value()).isEmpty();
            case "conflict" -> true;
            default -> false;
        };
    }

    public FieldResult buildResult(SourceDocument document, FieldDefinition field, ModelAnswers.Answer answer) {
        if (answer == null) {
            return FieldResult.unknown("No answer is recorded for this field.");
        }
        String note = answer.note() == null || answer.note().isBlank() ? null : answer.note().strip();
        return switch (statusOf(answer)) {
            case "conflict" -> conflictResult(document, answer, note);
            case "extracted" -> extractedResult(document, field, answer, note);
            default -> FieldResult.unknown(note);
        };
    }

    private FieldResult conflictResult(SourceDocument document, ModelAnswers.Answer answer, String note) {
        List<Provenance> candidates = quotedPassages(document, answer);
        if (candidates.size() < 2) {
            note = joinNotes(note, "Not every competing value could be located; read the document.");
        }
        return FieldResult.conflict(candidates, note);
    }

    private FieldResult extractedResult(SourceDocument document, FieldDefinition field, ModelAnswers.Answer answer,
                                  String note) {
        Optional<String> problem = validator.validate(field, answer.value());
        if (problem.isPresent()) {
            return FieldResult.unknown(joinNotes(note, "Rejected the model's value: " + problem.get() + "."));
        }
        List<QuoteLocator.Match> matches = locateQuotes(document, answer);
        if (matches.isEmpty()) {
            return FieldResult.unknown(joinNotes(note, "No supporting quote was found in the document."));
        }
        Confidence confidence = confidenceOf(answer.confidence());
        if (answer.derived()) {
            confidence = confidence.atMost(Confidence.MEDIUM);
        }
        // the brief: a date worked out from a relative time is never high, whatever the model claims
        if (field.type() == FieldType.DATE && !isWrittenIn(matches, answer.value().asText())) {
            confidence = confidence.atMost(Confidence.MEDIUM);
            note = joinNotes(note, "The date is not written in the quoted text, so it was worked out.");
        }
        boolean numeric = field.type() == FieldType.INTEGER || field.type() == FieldType.NUMBER;
        if (numeric && !isWrittenIn(matches, answer.value().decimalValue())) {
            confidence = confidence.atMost(Confidence.MEDIUM);
            note = joinNotes(note, "The number is not written in the quoted text, so it was converted or worked out.");
        }
        // one quote with a certain position is enough; otherwise the highlight may be in the wrong place
        if (matches.stream().allMatch(QuoteLocator.Match::ambiguous)) {
            confidence = confidence.atMost(Confidence.MEDIUM);
            note = joinNotes(note, "The quote occurs more than once; check that the highlighted place is the right one.");
        }
        return FieldResult.extracted(normaliseValue(field.type(), answer.value()), confidence, provenanceOf(matches), note);
    }

    private static boolean isWrittenIn(List<QuoteLocator.Match> matches, String date) {
        LocalDate value = LocalDate.parse(date);
        return matches.stream().anyMatch(match -> DateMention.writes(match.provenance().quote(), value));
    }

    private static boolean isWrittenIn(List<QuoteLocator.Match> matches, BigDecimal number) {
        return matches.stream().anyMatch(match -> NumberMention.writes(match.provenance().quote(), number));
    }

    private List<Provenance> quotedPassages(SourceDocument document, ModelAnswers.Answer answer) {
        return provenanceOf(locateQuotes(document, answer));
    }

    private static List<Provenance> provenanceOf(List<QuoteLocator.Match> matches) {
        return matches.stream().map(QuoteLocator.Match::provenance).distinct().toList();
    }

    private List<QuoteLocator.Match> locateQuotes(SourceDocument document, ModelAnswers.Answer answer) {
        if (answer.quotes() == null) {
            return List.of();
        }
        return answer.quotes().stream()
                .filter(Objects::nonNull)
                .flatMap(quote -> locator.locate(document.text(), quote.quote(), quote.context()).stream())
                .toList();
    }

    private static String statusOf(ModelAnswers.Answer answer) {
        return answer.status() == null ? "unknown" : answer.status().toLowerCase(Locale.ROOT);
    }

    /** A missing or unrecognised confidence counts as the weakest one. */
    private static Confidence confidenceOf(String text) {
        return Stream.of(Confidence.values())
                .filter(level -> level.name().equalsIgnoreCase(text))
                .findFirst()
                .orElse(Confidence.LOW);
    }

    /** Writes 500.0 as 500 and trims text, without changing what the value means. */
    private static JsonNode normaliseValue(FieldType type, JsonNode value) {
        if (type == FieldType.INTEGER || type == FieldType.NUMBER) {
            BigDecimal number = value.decimalValue().stripTrailingZeros();
            return number.scale() <= 0 ? LongNode.valueOf(number.longValueExact()) : value;
        }
        return value.isTextual() ? TextNode.valueOf(value.asText().strip()) : value;
    }

    private static String joinNotes(String first, String second) {
        return Stream.of(first, second).filter(Objects::nonNull).collect(Collectors.joining(" "));
    }
}
