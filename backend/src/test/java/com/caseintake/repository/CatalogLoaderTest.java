package com.caseintake.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.caseintake.RepositoryFiles;
import com.caseintake.exception.CatalogException;
import com.caseintake.model.catalog.FieldCatalog;
import com.caseintake.model.catalog.FieldDefinition;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

public class CatalogLoaderTest {

    private final CatalogLoader loader = new CatalogLoader();

    @TempDir
    Path folder;

    /** Checks the real catalog without assuming what is in it, so editing it does not break the build. */
    @Test
    public void loadsTheRealCatalogWhateverItHolds() throws IOException {
        Path file = RepositoryFiles.path("catalog/field_catalog.json");
        JsonNode written = new ObjectMapper().readTree(file.toFile());

        FieldCatalog catalog = loader.load(file);

        assertThat(catalog.version()).isNotBlank();
        assertThat(catalog.sections()).hasSize(written.path("sections").size());
        assertThat(catalog.fields()).hasSize(written.path("fields").size());
        assertThat(catalog.fields()).extracting(FieldDefinition::section)
                .isSubsetOf(catalog.sections().stream().map(FieldCatalog.Section::id).toList());
    }

    @Test
    public void picksUpAFieldItHasNeverSeen() throws IOException {
        FieldCatalog catalog = load("""
                {"id":"brand_new","label":"New","section":"s","type":"integer","validation":{"max":9}}""");

        assertThat(catalog.fields()).extracting(FieldDefinition::id).containsExactly("brand_new");
    }

    @Test
    public void refusesAnUnknownType() {
        assertThatThrownBy(() -> load("""
                {"id":"a","label":"A","section":"s","type":"boolean"}"""))
                .isInstanceOf(CatalogException.class);
    }

    @Test
    public void refusesAnUnknownValidationKeyInsteadOfIgnoringIt() {
        assertThatThrownBy(() -> load("""
                {"id":"a","label":"A","section":"s","type":"string","validation":{"maxLength":3}}"""))
                .isInstanceOf(CatalogException.class)
                .hasMessageContaining("maxLength");
    }

    @Test
    public void refusesACodedFieldWithoutOptions() {
        assertThatThrownBy(() -> load("""
                {"id":"a","label":"A","section":"s","type":"coded"}"""))
                .isInstanceOf(CatalogException.class)
                .hasMessageContaining("options");
    }

    private FieldCatalog load(String field) throws IOException {
        Path file = folder.resolve("catalog.json");
        Files.writeString(file, """
                {"catalog_version":"t","sections":[{"id":"s","label":"S"}],"fields":[%s]}""".formatted(field));
        return loader.load(file);
    }
}
