package com.caseintake.cli;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.caseintake.RepositoryFiles;
import com.caseintake.catalog.CatalogLoader;
import com.caseintake.document.DocumentReader;
import com.caseintake.duplicate.DuplicateDetector;
import com.caseintake.extraction.pipeline.ExtractionPipeline;
import com.caseintake.llm.LlmProvider;
import com.caseintake.llm.QuotaExhaustedException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

@ExtendWith(OutputCaptureExtension.class)
class PipelineRunnerTest {

    @TempDir
    Path folder;

    @Test
    void stopsOnASpentQuotaAndNamesEveryDocumentStillWaiting(CapturedOutput logs) throws IOException {
        Path documents = Files.createDirectory(folder.resolve("documents"));
        for (String id : new String[] {"A1", "A2", "A3"}) {
            Files.writeString(documents.resolve(id + ".txt"), "text of " + id);
        }
        var settings = new PipelineProperties(RepositoryFiles.frozenCatalog(), documents, null,
                folder.resolve("out"), folder.resolve("fixtures"),
                RepositoryFiles.path("schema/extraction.schema.json"), folder.resolve("reviews"),
                "test", "model", "", "", null, null, 1, null);
        var pipeline = mock(ExtractionPipeline.class);
        when(pipeline.extractDocument(any(), any(), any())).thenThrow(new QuotaExhaustedException("no allowance left"));
        var runner = new PipelineRunner(settings, new CatalogLoader(), new DocumentReader(), pipeline,
                mock(LlmProvider.class), new DuplicateDetector(), "extract");

        runner.run(null);

        verify(pipeline, times(1)).extractDocument(any(), any(), any());
        assertThat(logs).contains("Not processed: [A1, A2, A3]");
        assertThat(runner.getExitCode()).isEqualTo(1);
    }
}
