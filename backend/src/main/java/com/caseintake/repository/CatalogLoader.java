package com.caseintake.repository;

import com.caseintake.exception.CatalogException;
import com.caseintake.model.catalog.FieldCatalog;
import com.caseintake.model.catalog.FieldDefinition;
import com.caseintake.model.catalog.FieldType;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/** Reads a catalog file and rejects anything the pipeline could not honour. */
@Component
public class CatalogLoader {

    private final ObjectMapper mapper = new ObjectMapper();

    public FieldCatalog load(Path file) {
        FieldCatalog catalog;
        try {
            catalog = mapper.readValue(file.toFile(), FieldCatalog.class);
        } catch (IOException e) {
            throw new CatalogException("Cannot read catalog " + file + ": " + e.getMessage(), e);
        }
        check(catalog);
        return catalog;
    }

    private void check(FieldCatalog catalog) {
        require(catalog.version() != null, "catalog_version is missing");
        require(catalog.sections() != null && !catalog.sections().isEmpty(), "sections are missing");
        require(catalog.fields() != null && !catalog.fields().isEmpty(), "fields are missing");

        Set<String> sections = catalog.sections().stream()
                .map(FieldCatalog.Section::id)
                .collect(Collectors.toSet());
        Set<String> seen = new HashSet<>();
        for (FieldDefinition field : catalog.fields()) {
            require(field.id() != null && !field.id().isBlank(), "a field has no id");
            String where = "field '" + field.id() + "': ";
            require(seen.add(field.id()), where + "id is used twice");
            require(field.type() != null, where + "type is missing");
            require(sections.contains(field.section()), where + "unknown section '" + field.section() + "'");
            boolean coded = field.type() == FieldType.CODED || field.type() == FieldType.CODED_MULTI;
            require(!coded || !field.options().isEmpty(), where + "a coded field needs options");
            checkPattern(field, where);
        }
    }

    private void checkPattern(FieldDefinition field, String where) {
        String pattern = field.validation().pattern();
        if (pattern == null) {
            return;
        }
        try {
            Pattern.compile(pattern);
        } catch (PatternSyntaxException e) {
            throw new CatalogException(where + "invalid pattern " + pattern, e);
        }
    }

    private static void require(boolean condition, String message) {
        if (!condition) {
            throw new CatalogException(message);
        }
    }
}
