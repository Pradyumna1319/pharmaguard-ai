package com.caseintake.repository;

import com.caseintake.exception.LlmException;
import com.caseintake.model.llm.CallKey;
import com.caseintake.model.llm.LlmRequest;
import com.caseintake.model.llm.LlmResponse;
import com.caseintake.util.JsonFiles;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

/** Request and response files under fixtures/&lt;document&gt;/. Headers and keys are never written. */
public class FixtureStore {

    private static final String REQUEST = ".request.json";
    private static final String RESPONSE = ".response.json";

    private final Path folder;
    private final ObjectMapper mapper = new ObjectMapper();

    public FixtureStore(Path folder) {
        this.folder = folder;
    }

    /** The recorded response. Fails if it was recorded for a different version of the document. */
    public Optional<LlmResponse> readResponse(LlmRequest request) {
        CallKey key = request.key();
        Path requestFile = recordingFile(key, REQUEST);
        Path responseFile = recordingFile(key, RESPONSE);
        if (!Files.exists(requestFile) || !Files.exists(responseFile)) {
            return Optional.empty();
        }
        String recordedHash = readJson(requestFile).path("documentSha256").asText();
        if (!recordedHash.equals(request.documentSha256())) {
            throw new LlmException("Document " + key.documentId() + " has changed since it was recorded; "
                    + "run the pipeline with a key to record it again");
        }
        ObjectNode saved = readJson(responseFile);
        return Optional.of(new LlmResponse(saved.path("model").asText(), saved.path("text").asText(),
                saved.path("raw").asText()));
    }

    /** Whether exactly this request was recorded, so a rerun need not spend quota on it again. */
    public boolean hasIdenticalRequest(LlmRequest request, String model) {
        Path requestFile = recordingFile(request.key(), REQUEST);
        return Files.exists(requestFile) && readJson(requestFile).equals(toRecord(request, model));
    }

    public void save(LlmRequest request, LlmResponse response) {
        ObjectNode saved = mapper.createObjectNode()
                .put("model", response.model())
                .put("text", response.text())
                .put("raw", response.raw());
        JsonFiles.write(recordingFile(request.key(), RESPONSE), saved);
        JsonFiles.write(recordingFile(request.key(), REQUEST), toRecord(request, response.model()));
    }

    /** Removes recordings of a document that the latest run did not use, so replay cannot pick them up. */
    public void deleteUnusedRecordings(String documentId, Set<CallKey> used) {
        Path documentFolder = folder.resolve(documentId);
        if (!Files.isDirectory(documentFolder)) {
            return;
        }
        Set<String> stems = used.stream().map(CallKey::fileStem).collect(java.util.stream.Collectors.toSet());
        try (Stream<Path> files = Files.list(documentFolder)) {
            for (Path path : files.toList()) {
                String name = path.getFileName().toString();
                String stem = name.substring(0, name.indexOf('.'));
                if (!stems.contains(stem)) {
                    Files.delete(path);
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot tidy " + documentFolder, e);
        }
    }

    private ObjectNode toRecord(LlmRequest request, String model) {
        ObjectNode node = mapper.createObjectNode()
                .put("documentId", request.key().documentId())
                .put("documentSha256", request.documentSha256())
                .put("stage", request.key().stage().name())
                .put("caseIndex", request.key().caseIndex())
                .put("attempt", request.key().attempt())
                .put("model", model)
                .put("system", request.system())
                .put("prompt", request.prompt());
        node.set("responseSchema", request.responseSchema());
        return node;
    }

    private Path recordingFile(CallKey key, String suffix) {
        return folder.resolve(key.documentId()).resolve(key.fileStem() + suffix);
    }

    private ObjectNode readJson(Path path) {
        try {
            return (ObjectNode) mapper.readTree(path.toFile());
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read fixture " + path, e);
        }
    }
}
