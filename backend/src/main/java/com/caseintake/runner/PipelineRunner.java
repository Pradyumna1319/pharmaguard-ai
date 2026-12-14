package com.caseintake.runner;

import com.caseintake.client.LlmProvider;
import com.caseintake.config.PipelineProperties;
import com.caseintake.exception.QuotaExhaustedException;
import com.caseintake.model.catalog.FieldCatalog;
import com.caseintake.model.document.SourceDocument;
import com.caseintake.model.result.DocumentResult;
import com.caseintake.model.result.DuplicateReport;
import com.caseintake.repository.CatalogLoader;
import com.caseintake.repository.DocumentReader;
import com.caseintake.repository.OutputWriter;
import com.caseintake.service.DuplicateDetector;
import com.caseintake.service.extraction.ExtractionPipeline;
import com.caseintake.util.JsonFiles;
import com.caseintake.util.LogSanitizer;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.ExitCodeGenerator;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** Processes every document. A failure leaves that document's earlier output untouched. */
@Component
@ConditionalOnProperty("app.mode")
public class PipelineRunner implements ApplicationRunner, ExitCodeGenerator {

    private static final Logger LOG = LoggerFactory.getLogger(PipelineRunner.class);

    private final PipelineProperties settings;
    private final CatalogLoader catalogLoader;
    private final DocumentReader documentReader;
    private final ExtractionPipeline pipeline;
    private final LlmProvider provider;
    private final DuplicateDetector duplicates;
    private final String mode;
    private int exitCode;

    public PipelineRunner(PipelineProperties settings, CatalogLoader catalogLoader, DocumentReader documentReader,
                   ExtractionPipeline pipeline, LlmProvider provider, DuplicateDetector duplicates,
                   @Value("${app.mode}") String mode) {
        this.mode = mode;
        this.duplicates = duplicates;
        this.settings = settings;
        this.catalogLoader = catalogLoader;
        this.documentReader = documentReader;
        this.pipeline = pipeline;
        this.provider = provider;
    }

    @Override
    public void run(ApplicationArguments arguments) {
        try {
            processAll();
        } catch (RuntimeException e) {
            // the catalog, the schema or the documents folder could not be read
            LOG.error("run stopped: {}: {}", e.getClass().getSimpleName(), LogSanitizer.sanitize(e.getMessage()));
            exitCode = 1;
        }
    }

    private void processAll() {
        FieldCatalog catalog = catalogLoader.load(settings.catalog());
        OutputWriter writer = new OutputWriter(settings.output(), settings.schema());
        List<String> failed = new ArrayList<>();
        List<SourceDocument> documents = documentReader.readAll(settings.documents(), settings.stretchDocuments());
        List<DocumentResult> results = new ArrayList<>();
        LOG.info("run started: mode {}, provider {}, {} document(s), {} catalog field(s)", mode,
                mode.equals("extract") ? settings.provider() + "/" + settings.model() : "recordings",
                documents.size(), catalog.fields().size());
        long started = System.nanoTime();
        for (SourceDocument document : documents) {
            long began = System.nanoTime();
            try {
                DocumentResult result = pipeline.extractDocument(document, catalog, provider);
                writer.write(result);
                results.add(result);
                LOG.info("{}: {} case(s) {} in {} ms", document.id(), result.cases().size(), result.flags(),
                        millisSince(began));
            } catch (QuotaExhaustedException e) {
                LOG.error("{}: {}. Stopping; run again later to continue.", document.id(), LogSanitizer.sanitize(e.getMessage()));
                // name everything still waiting, not only the document that hit the limit
                documents.subList(documents.indexOf(document), documents.size())
                        .forEach(waiting -> failed.add(waiting.id()));
                break;
            } catch (RuntimeException e) {
                LOG.error("{}: failed: {}: {}", document.id(), e.getClass().getSimpleName(), LogSanitizer.sanitize(e.getMessage()));
                LOG.debug("{}: stack", document.id(), stackOnly(e));
                failed.add(document.id());
            }
        }
        // comparing an incomplete set could hide a duplicate, so the earlier file is kept instead
        if (failed.isEmpty()) {
            try {
                DuplicateReport report = duplicates.detect(documents, results, catalog, provider);
                JsonFiles.write(settings.output().resolve("duplicates.json"), report);
                LOG.info("duplicates: {}", report.groups().stream().map(DuplicateReport.Group::documentIds).toList());
            } catch (RuntimeException e) {
                LOG.error("duplicates: failed: {}: {}", e.getClass().getSimpleName(), LogSanitizer.sanitize(e.getMessage()));
                failed.add("duplicates");
            }
        }
        if (!failed.isEmpty()) {
            LOG.error("Not processed: {}", failed);
            exitCode = 1;
        }
        LOG.info("run finished: {} succeeded, {} failed, {} ms", results.size(), failed.size(), millisSince(started));
    }

    private static long millisSince(long start) {
        return java.time.Duration.ofNanos(System.nanoTime() - start).toMillis();
    }

    /** Where it failed, without the messages, which may carry file content. */
    private static Throwable stackOnly(Throwable error) {
        Throwable copy = new Throwable(error.getClass().getName());
        copy.setStackTrace(error.getStackTrace());
        return copy;
    }

    @Override
    public int getExitCode() {
        return exitCode;
    }
}
