package com.caseintake.dto;

import com.caseintake.model.result.DocumentResult;
import com.caseintake.model.review.Review;
import com.caseintake.model.review.ReviewAction;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.List;
import java.util.Map;

/** What the screen receives. No file system paths appear in any of these. */
public final class ApiResponses {

    private ApiResponses() {
    }

    /** caseCount is null while the pipeline has produced no output for the document. */
    public record Summary(String id, String title, Integer caseCount, List<String> flags, int reviewed, int reviewable,
                   int toCheck) {
    }

    /** output holds the model's results unchanged; reviews are the decisions made on top of them. */
    public record Detail(String id, String title, String text, DocumentResult output,
                  Map<Integer, Map<String, Review>> reviews) {
    }

    public record ReviewRequest(ReviewAction action, JsonNode value) {
    }
}
