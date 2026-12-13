package com.caseintake.extraction.pipeline;

import com.caseintake.extraction.model.DocumentResult;
import com.caseintake.support.JsonFiles;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.networknt.schema.JsonSchema;
import com.networknt.schema.JsonSchemaFactory;
import com.networknt.schema.SpecVersion;
import com.networknt.schema.ValidationMessage;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;

/** Writes one output file, after checking it against the supplied schema. */
public class OutputWriter {

    private final Path folder;
    private final JsonSchema schema;
    private final ObjectMapper mapper = new ObjectMapper();

    public OutputWriter(Path folder, Path schemaFile) {
        this.folder = folder;
        try (InputStream stream = Files.newInputStream(schemaFile)) {
            this.schema = JsonSchemaFactory.getInstance(SpecVersion.VersionFlag.V7).getSchema(stream);
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read schema " + schemaFile, e);
        }
    }

    public void write(DocumentResult result) {
        Set<ValidationMessage> problems = schema.validate(mapper.valueToTree(result));
        if (!problems.isEmpty()) {
            throw new IllegalStateException("Output for " + result.documentId() + " breaks the schema: " + problems);
        }
        JsonFiles.write(folder.resolve(result.documentId() + ".json"), result);
    }
}
