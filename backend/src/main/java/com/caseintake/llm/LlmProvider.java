package com.caseintake.llm;

import java.util.Optional;

public interface LlmProvider {

    /** The answer, or empty when this provider holds no recording for the call. Live providers always answer. */
    Optional<LlmResponse> complete(LlmRequest request);

    /** Called once every call for a document has been made successfully. */
    default void documentCompleted(String documentId) {
    }
}
