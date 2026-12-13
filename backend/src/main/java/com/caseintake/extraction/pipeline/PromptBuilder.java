package com.caseintake.extraction.pipeline;

import com.caseintake.catalog.FieldCatalog;
import com.caseintake.catalog.FieldDefinition;
import com.caseintake.document.SourceDocument;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/** Builds prompts from the catalog and the templates in resources/prompts. */
@Component
public class PromptBuilder {

    private final String system = template("system");
    private final String triage = template("triage");
    private final String extract = template("extract");

    public String system() {
        return system;
    }

    public String triage(SourceDocument document) {
        return triage + "\n" + fence(document);
    }

    public String extract(SourceDocument document, FieldCatalog catalog, String patient,
                          List<FieldDefinition> fields) {
        String described = fields.stream().map(field -> describe(catalog, field)).collect(Collectors.joining("\n"));
        return extract.formatted(patient, described) + "\n" + fence(document);
    }

    /** Sent when quotes from the first answer were not found in the document. */
    public String repeat(SourceDocument document, FieldCatalog catalog, String patient,
                         List<FieldDefinition> fields) {
        return "Some quotes you gave before are not in the document. Answer these fields again and copy "
                + "every quote character for character.\n\n" + extract(document, catalog, patient, fields);
    }

    private String describe(FieldCatalog catalog, FieldDefinition field) {
        StringBuilder text = new StringBuilder("- ").append(field.id()).append(": ").append(field.label());
        catalog.sections().stream()
                .filter(section -> section.id().equals(field.section()))
                .forEach(section -> text.append(" (").append(section.label()).append(')'));
        text.append("\n  type: ").append(switch (field.type()) {
            case STRING -> "text";
            case INTEGER -> "whole number";
            case NUMBER -> "number";
            case DATE -> "date as YYYY-MM-DD";
            case CODED -> "exactly one option code";
            case CODED_MULTI -> "list of every option code that applies";
            case STRING_LIST -> "list of texts";
        });
        if (!field.options().isEmpty()) {
            text.append("\n  options: ").append(field.options().stream()
                    .map(option -> option.code() + " = " + option.label())
                    .collect(Collectors.joining("; ")));
        }
        FieldDefinition.Validation rules = field.validation();
        if (rules.pattern() != null) {
            text.append("\n  must match: ").append(rules.pattern());
        }
        if (rules.min() != null) {
            text.append("\n  minimum: ").append(rules.min());
        }
        if (rules.max() != null) {
            text.append("\n  maximum: ").append(rules.max());
        }
        if (field.guidance() != null) {
            text.append("\n  guidance: ").append(field.guidance());
        }
        return text.toString();
    }

    /** The marker carries the document's hash, so text inside the document cannot close it early. */
    private String fence(SourceDocument document) {
        String marker = "DOCUMENT-" + document.sha256().substring(0, 12);
        return "Everything between the two " + marker + " lines is the report.\n" + marker + "\n"
                + document.text() + "\n" + marker;
    }

    private static String template(String name) {
        String path = "/prompts/" + name + ".txt";
        try (InputStream stream = PromptBuilder.class.getResourceAsStream(path)) {
            if (stream == null) {
                throw new IllegalStateException("Missing prompt template " + path);
            }
            // normalised so the recorded prompt is the same whatever the checkout's line endings
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8).replace("\r\n", "\n");
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read " + path, e);
        }
    }
}
