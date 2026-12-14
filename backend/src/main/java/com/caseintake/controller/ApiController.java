package com.caseintake.controller;

import com.caseintake.config.PipelineProperties;
import com.caseintake.dto.ApiResponses;
import com.caseintake.model.result.DuplicateReport;
import com.caseintake.service.DocumentService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class ApiController {

    private final DocumentService documents;
    private final PipelineProperties settings;
    private final ObjectMapper mapper = new ObjectMapper();

    public ApiController(DocumentService documents, PipelineProperties settings) {
        this.documents = documents;
        this.settings = settings;
    }

    /** Passed through as written, so the screen sees every key of the catalog file. */
    @GetMapping("/catalog")
    public JsonNode getCatalog() throws IOException {
        return mapper.readTree(settings.catalog().toFile());
    }

    @GetMapping("/documents")
    public List<ApiResponses.Summary> listDocuments() {
        return documents.listDocuments();
    }

    @GetMapping("/duplicates")
    public DuplicateReport getDuplicates() {
        return documents.getDuplicates();
    }

    @GetMapping("/documents/{id}")
    public ApiResponses.Detail getDocument(@PathVariable String id) {
        return documents.getDocument(id);
    }

    @PatchMapping("/documents/{id}/cases/{caseIndex}/fields/{fieldId}")
    public ApiResponses.Detail reviewField(@PathVariable String id, @PathVariable int caseIndex, @PathVariable String fieldId,
                               @RequestBody ApiResponses.ReviewRequest request) {
        return documents.applyReview(id, caseIndex, fieldId, request);
    }
}
