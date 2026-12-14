package com.caseintake.api;

import com.caseintake.catalog.CatalogException;
import com.caseintake.review.InvalidReviewException;
import java.io.IOException;
import java.io.UncheckedIOException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/**
 * Turns every failure into one response shape with a message fit for the screen. The parent class covers
 * Spring's own errors, such as an unreadable request body, an unknown address or a wrong method.
 * Logs name the kind and place of a failure, never its message, which may carry typed or file content.
 */
@RestControllerAdvice
class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger LOG = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(NotFoundException.class)
    ProblemDetail notFound(NotFoundException e) {
        LOG.warn("request for something that does not exist");
        return problem(HttpStatus.NOT_FOUND, e.getMessage());
    }

    @ExceptionHandler(InvalidReviewException.class)
    ProblemDetail invalidReview(InvalidReviewException e) {
        LOG.warn("review refused as invalid");
        return problem(HttpStatus.BAD_REQUEST, e.getMessage());
    }

    @ExceptionHandler(CatalogException.class)
    ProblemDetail brokenCatalog(CatalogException e) {
        log(e);
        return problem(HttpStatus.INTERNAL_SERVER_ERROR, "The field catalog is not valid. See the server log.");
    }

    @ExceptionHandler({UncheckedIOException.class, IOException.class})
    ProblemDetail unreadableFile(Exception e) {
        log(e);
        return problem(HttpStatus.INTERNAL_SERVER_ERROR, "The server could not read its files. See the server log.");
    }

    @ExceptionHandler(Exception.class)
    ProblemDetail unexpected(Exception e) {
        log(e);
        return problem(HttpStatus.INTERNAL_SERVER_ERROR, "Something went wrong on the server. See the server log.");
    }

    private static void log(Exception e) {
        StackTraceElement at = e.getStackTrace().length > 0 ? e.getStackTrace()[0] : null;
        LOG.error("request failed: {} at {}", e.getClass().getName(), at);
    }

    private static ProblemDetail problem(HttpStatus status, String detail) {
        return ProblemDetail.forStatusAndDetail(status, detail);
    }
}
