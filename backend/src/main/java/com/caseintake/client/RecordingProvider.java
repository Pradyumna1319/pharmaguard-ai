package com.caseintake.client;

import com.caseintake.model.llm.CallKey;
import com.caseintake.model.llm.LlmRequest;
import com.caseintake.model.llm.LlmResponse;
import com.caseintake.repository.FixtureStore;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Wraps a live provider: records every exchange and reuses a recording of an identical request. */
public class RecordingProvider implements LlmProvider {

    private static final Logger LOG = LoggerFactory.getLogger(RecordingProvider.class);

    private final LlmProvider live;
    private final FixtureStore store;
    private final String model;
    private final Set<CallKey> used = new HashSet<>();

    public RecordingProvider(LlmProvider live, FixtureStore store, String model) {
        this.live = live;
        this.store = store;
        this.model = model;
    }

    @Override
    public Optional<LlmResponse> complete(LlmRequest request) {
        used.add(request.key());
        if (store.hasIdenticalRequest(request, model)) {
            Optional<LlmResponse> recorded = store.readResponse(request);
            if (recorded.isPresent()) {
                LOG.debug("{} {}: reused recording", request.key().documentId(), request.key().fileStem());
                return recorded;
            }
        }
        LOG.info("{} {}: calling {}", request.key().documentId(), request.key().fileStem(), model);
        Optional<LlmResponse> response = live.complete(request);
        response.ifPresent(answer -> store.save(request, answer));
        return response;
    }

    @Override
    public void documentCompleted(String documentId) {
        store.deleteUnusedRecordings(documentId, used.stream()
                .filter(key -> key.documentId().equals(documentId))
                .collect(Collectors.toSet()));
    }
}
