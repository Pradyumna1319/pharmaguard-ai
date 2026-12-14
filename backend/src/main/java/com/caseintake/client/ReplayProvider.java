package com.caseintake.client;

import com.caseintake.model.llm.LlmRequest;
import com.caseintake.model.llm.LlmResponse;
import com.caseintake.repository.FixtureStore;
import java.util.Optional;

/** Answers from recordings only. No network, no key. */
public class ReplayProvider implements LlmProvider {

    private final FixtureStore store;

    public ReplayProvider(FixtureStore store) {
        this.store = store;
    }

    @Override
    public Optional<LlmResponse> complete(LlmRequest request) {
        return store.readResponse(request);
    }
}
