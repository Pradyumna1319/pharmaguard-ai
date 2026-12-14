package com.caseintake.extraction.pipeline;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.List;
import java.util.Map;

/** The shapes the model is asked to return. Nothing here is trusted until it has been checked. */
final class ModelAnswers {

    private ModelAnswers() {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record CaseSearch(List<Patient> patients) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Patient(String label, String description, boolean identifiable, boolean reporter,
                   boolean suspectDrug, boolean adverseEvent) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Extraction(Map<String, Answer> fields) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Answer(String status, JsonNode value, String confidence, boolean derived,
                  List<Quote> quotes, String note) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Quote(String quote, String context) {
    }
}
