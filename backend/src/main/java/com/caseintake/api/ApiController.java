package com.caseintake.api;

import com.caseintake.cli.PipelineProperties;
import com.caseintake.duplicate.DuplicateReport;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.util.List;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
class ApiController {

    private final DocumentService documents;
    private final PipelineProperties settings;
    private final ObjectMapper mapper = new ObjectMapper();

    ApiController(DocumentService documents, PipelineProperties settings) {
        this.documents = documents;
        this.settings = settings;
    }

    /** Passed through as written, so the screen sees every key of the catalog file. */
    @GetMapping("/catalog")
    JsonNode getCatalog() throws IOException {
        return mapper.readTree(settings.catalog().toFile());
    }

    @GetMapping("/documents")
    List<ApiResponses.Summary> listDocuments() {
        return documents.listDocuments();
    }

    @GetMapping("/duplicates")
    DuplicateReport getDuplicates() {
        return documents.getDuplicates();
    }

    @GetMapping("/documents/{id}")
    ApiResponses.Detail getDocument(@PathVariable String id) {
        return documents.getDocument(id);
    }

    @PatchMapping("/documents/{id}/cases/{caseIndex}/fields/{fieldId}")
    ApiResponses.Detail reviewField(@PathVariable String id, @PathVariable int caseIndex, @PathVariable String fieldId,
                               @RequestBody ApiResponses.ReviewRequest request) {
        return documents.applyReview(id, caseIndex, fieldId, request);
    }
}
