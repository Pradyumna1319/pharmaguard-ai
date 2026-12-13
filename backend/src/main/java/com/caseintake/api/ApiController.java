package com.caseintake.api;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import com.caseintake.cli.PipelineProperties;
import com.caseintake.duplicate.DuplicateReport;
import com.caseintake.review.InvalidReviewException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
class ApiController {

    private static final Logger LOG = LoggerFactory.getLogger(ApiController.class);

    private final DocumentService documents;
    private final PipelineProperties settings;
    private final ObjectMapper mapper = new ObjectMapper();

    ApiController(DocumentService documents, PipelineProperties settings) {
        this.documents = documents;
        this.settings = settings;
    }

    /** Passed through as written, so the screen sees every key of the catalog file. */
    @GetMapping("/catalog")
    JsonNode catalog() throws IOException {
        return mapper.readTree(settings.catalog().toFile());
    }

    @GetMapping("/documents")
    List<ApiResponses.Summary> list() {
        return documents.list();
    }

    @GetMapping("/duplicates")
    DuplicateReport duplicates() {
        return documents.duplicates();
    }

    @GetMapping("/documents/{id}")
    ApiResponses.Detail one(@PathVariable String id) {
        return documents.find(id);
    }

    @PatchMapping("/documents/{id}/cases/{caseIndex}/fields/{fieldId}")
    ApiResponses.Detail review(@PathVariable String id, @PathVariable int caseIndex, @PathVariable String fieldId,
                               @RequestBody ApiResponses.ReviewRequest request) {
        return documents.review(id, caseIndex, fieldId, request);
    }

    @ExceptionHandler({InvalidReviewException.class, HttpMessageNotReadableException.class})
    ProblemDetail invalid(Exception e) {
        String detail = e instanceof InvalidReviewException ? e.getMessage() : "The request body cannot be read.";
        // the detail can repeat the value that was typed, so only the kind of problem is logged
        LOG.warn("request refused as invalid: {}", e.getClass().getSimpleName());
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, detail);
    }

    @ExceptionHandler(NotFoundException.class)
    ProblemDetail notFound(NotFoundException e) {
        LOG.warn("request for something that does not exist");
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, e.getMessage());
    }

    @ExceptionHandler({RuntimeException.class, IOException.class})
    ProblemDetail failed(Exception e) {
        // the type and place of the failure, not its message, which may carry file content
        StackTraceElement at = e.getStackTrace().length > 0 ? e.getStackTrace()[0] : null;
        LOG.error("request failed: {} at {}", e.getClass().getName(), at);
        return ProblemDetail.forStatusAndDetail(HttpStatus.INTERNAL_SERVER_ERROR,
                "The server could not read its files. See the server log.");
    }
}
