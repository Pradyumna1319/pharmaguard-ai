package com.caseintake.config;

import java.nio.file.Path;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** Settings from application.properties; any of them can be overridden on the command line. */
@ConfigurationProperties("pipeline")
public record PipelineProperties(
        Path catalog,
        Path documents,
        Path stretchDocuments,
        Path output,
        Path fixtures,
        Path schema,
        Path reviews,
        String provider,
        String model,
        String apiKey,
        String baseUrl,
        Duration timeout,
        Duration minInterval,
        int maxTries,
        Duration firstBackoff,
        Double temperature,
        String reasoningEffort) {
}
