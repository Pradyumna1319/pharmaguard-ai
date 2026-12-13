package com.caseintake.api;

import com.caseintake.extraction.model.DocumentResult;
import com.caseintake.review.Review;
import com.caseintake.review.ReviewAction;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.List;
import java.util.Map;

/** What the screen receives. No file system paths appear in any of these. */
final class ApiResponses {

    private ApiResponses() {
    }

    /** caseCount is null while the pipeline has produced no output for the document. */
    record Summary(String id, String title, Integer caseCount, List<String> flags, int reviewed, int reviewable,
                   int toCheck) {
    }

    /** output holds the model's results unchanged; reviews are the decisions made on top of them. */
    record Detail(String id, String title, String text, DocumentResult output,
                  Map<Integer, Map<String, Review>> reviews) {
    }

    record ReviewRequest(ReviewAction action, JsonNode value) {
    }
}
