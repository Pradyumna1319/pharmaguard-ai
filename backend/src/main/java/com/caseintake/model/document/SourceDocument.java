package com.caseintake.model.document;

/**
 * A document exactly as stored. The text is never trimmed or normalised, because quote positions
 * refer to it. The hash detects a document that changed after its model answers were recorded.
 */
public record SourceDocument(String id, String text, String sha256) {
}
