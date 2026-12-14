package com.caseintake.client;

import com.caseintake.model.llm.LlmRequest;
import com.caseintake.model.llm.LlmResponse;
import java.util.Optional;

public interface LlmProvider {

    /** The answer, or empty when this provider holds no recording for the call. Live providers always answer. */
    public Optional<LlmResponse> complete(LlmRequest request);

    /** Called once every call for a document has been made successfully. */
    public default void documentCompleted(String documentId) {
    }
}
