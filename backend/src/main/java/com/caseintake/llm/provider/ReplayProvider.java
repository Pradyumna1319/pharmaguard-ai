package com.caseintake.llm.provider;

import com.caseintake.llm.LlmProvider;
import com.caseintake.llm.LlmRequest;
import com.caseintake.llm.LlmResponse;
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
