package com.caseintake.repository;

import com.caseintake.config.PipelineProperties;
import com.caseintake.model.result.DocumentResult;
import com.caseintake.model.result.FieldResult;
import com.caseintake.model.review.Review;
import com.caseintake.model.review.ReviewAction;
import com.caseintake.util.JsonFiles;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.stereotype.Component;

/**
 * Decisions per document in reviews/&lt;id&gt;.json, as case index to field id to decision. Kept apart
 * from out/, so replay still reproduces it.
 */
@Component
public class ReviewStore {

    private static final TypeReference<LinkedHashMap<Integer, LinkedHashMap<String, Review>>> TYPE =
            new TypeReference<>() {
            };

    private final PipelineProperties settings;
    private final ObjectMapper mapper = new ObjectMapper();

    public ReviewStore(PipelineProperties settings) {
        this.settings = settings;
    }

    /** Only decisions that still apply: if a new run changed a field's result, its decision is ignored. */
    public synchronized Map<Integer, Map<String, Review>> activeDecisions(DocumentResult result) {
        Map<Integer, Map<String, Review>> current = new LinkedHashMap<>();
        Map<Integer, LinkedHashMap<String, Review>> saved = read(result.documentId());
        result.cases().forEach(item -> {
            Map<String, Review> kept = new LinkedHashMap<>();
            saved.getOrDefault(item.caseIndex(), new LinkedHashMap<>()).forEach((fieldId, review) -> {
                FieldResult field = item.fields().get(fieldId);
                if (field != null && fingerprintOf(field).equals(review.basis())) {
                    kept.put(fieldId, review);
                }
            });
            if (!kept.isEmpty()) {
                current.put(item.caseIndex(), kept);
            }
        });
        return current;
    }

    public synchronized void save(String documentId, int caseIndex, String fieldId, Review review) {
        LinkedHashMap<Integer, LinkedHashMap<String, Review>> all = read(documentId);
        LinkedHashMap<String, Review> fields = all.computeIfAbsent(caseIndex, index -> new LinkedHashMap<>());
        if (review.action() == ReviewAction.RESET) {
            fields.remove(fieldId);
        } else {
            fields.put(fieldId, review);
        }
        JsonFiles.write(file(documentId), all);
    }

    public String fingerprintOf(FieldResult field) {
        try {
            byte[] bytes = mapper.writeValueAsString(field).getBytes(StandardCharsets.UTF_8);
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes), 0, 8);
        } catch (JsonProcessingException | NoSuchAlgorithmException e) {
            throw new IllegalStateException("Cannot fingerprint a field result", e);
        }
    }

    private LinkedHashMap<Integer, LinkedHashMap<String, Review>> read(String documentId) {
        Path file = file(documentId);
        if (!Files.exists(file)) {
            return new LinkedHashMap<>();
        }
        try {
            return mapper.readValue(file.toFile(), TYPE);
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read the reviews of " + documentId, e);
        }
    }

    private Path file(String documentId) {
        return settings.reviews().resolve(documentId + ".json");
    }
}
