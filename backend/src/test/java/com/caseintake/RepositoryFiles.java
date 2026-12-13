package com.caseintake;

import java.nio.file.Path;

/** Tests run inside backend/, one level below the supplied assignment files. */
public final class RepositoryFiles {

    private RepositoryFiles() {
    }

    /** A frozen copy of the supplied catalog, for tests that depend on its particular fields. */
    public static Path frozenCatalog() {
        return Path.of("src", "test", "resources", "catalog", "field_catalog.json");
    }

    public static Path path(String relative) {
        return Path.of("..").resolve(relative);
    }
}
