package com.caseintake.extraction.validation;

import com.caseintake.catalog.FieldDefinition;
import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/** Checks a value against its catalog definition. Mirrors tools/check.py and is never more lenient. */
@Component
public class ValueValidator {

    /**
     * The one rule not expressed in the catalog: this option means "no other option applies", so it
     * cannot be combined with any. The catalog has no validation key for it.
     */
    private static final String EXCLUSIVE_OPTION = "none";

    private static final Pattern ISO_DATE = Pattern.compile("\\d{4}-\\d{2}-\\d{2}");

    /** The reason the value is invalid, or empty when it is acceptable. */
    public Optional<String> validate(FieldDefinition field, JsonNode value) {
        if (value == null || value.isNull()) {
            return Optional.of("no value");
        }
        return Optional.ofNullable(switch (field.type()) {
            case STRING -> checkString(field, value);
            case INTEGER -> checkNumber(field, value, true);
            case NUMBER -> checkNumber(field, value, false);
            case DATE -> checkDate(value);
            case CODED -> checkCode(field, value);
            case CODED_MULTI -> checkCodes(field, value);
            case STRING_LIST -> checkStrings(value);
        });
    }

    private String checkString(FieldDefinition field, JsonNode value) {
        if (!value.isTextual() || value.asText().isBlank()) {
            return "text expected";
        }
        String pattern = field.validation().pattern();
        // lookingAt anchors at the start only, like Python's re.match in the checker
        if (pattern != null && !Pattern.compile(pattern).matcher(value.asText()).lookingAt()) {
            return "does not match pattern " + pattern;
        }
        return null;
    }

    private String checkNumber(FieldDefinition field, JsonNode value, boolean whole) {
        if (!value.isNumber() || !Double.isFinite(value.asDouble())) {
            return "number expected";
        }
        BigDecimal number = value.decimalValue();
        if (whole && number.stripTrailingZeros().scale() > 0) {
            return "whole number expected";
        }
        BigDecimal min = field.validation().min();
        BigDecimal max = field.validation().max();
        if (min != null && number.compareTo(min) < 0) {
            return "below minimum " + min;
        }
        if (max != null && number.compareTo(max) > 0) {
            return "above maximum " + max;
        }
        return null;
    }

    private String checkDate(JsonNode value) {
        if (value.isTextual() && ISO_DATE.matcher(value.asText()).matches()) {
            try {
                LocalDate.parse(value.asText());
                return null;
            } catch (DateTimeParseException e) {
                return "not a real calendar date: " + value.asText();
            }
        }
        return "date as YYYY-MM-DD expected";
    }

    private String checkCode(FieldDefinition field, JsonNode value) {
        return value.isTextual() && field.hasOption(value.asText()) ? null : "not an option code: " + value;
    }

    private String checkCodes(FieldDefinition field, JsonNode value) {
        if (!value.isArray() || value.isEmpty()) {
            return "non-empty list of option codes expected";
        }
        Set<String> seen = new HashSet<>();
        for (JsonNode item : value) {
            String problem = checkCode(field, item);
            if (problem != null) {
                return problem;
            }
            if (!seen.add(item.asText())) {
                return "option repeated: " + item.asText();
            }
        }
        if (seen.size() > 1 && seen.contains(EXCLUSIVE_OPTION)) {
            return "'" + EXCLUSIVE_OPTION + "' cannot be combined with other options";
        }
        return null;
    }

    private String checkStrings(JsonNode value) {
        if (!value.isArray()) {
            return "list of text expected";
        }
        for (JsonNode item : value) {
            if (!item.isTextual() || item.asText().isBlank()) {
                return "list of text expected";
            }
        }
        return null;
    }
}
