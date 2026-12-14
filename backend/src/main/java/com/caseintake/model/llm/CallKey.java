package com.caseintake.model.llm;

/**
 * Identifies one model call. Recordings are filed under this and nothing else, so replay still finds
 * them after the catalog or a prompt has changed.
 */
public record CallKey(String documentId, Stage stage, int caseIndex, int attempt) {

    public enum Stage {
        FIND_CASES, EXTRACT, DUPLICATES
    }

    public String fileStem() {
        return stage.name().toLowerCase(java.util.Locale.ROOT) + "-" + caseIndex + "-" + attempt;
    }
}
