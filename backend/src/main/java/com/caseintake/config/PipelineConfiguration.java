package com.caseintake.config;

import com.caseintake.client.GeminiProvider;
import com.caseintake.client.HttpLlmProvider;
import com.caseintake.client.LlmProvider;
import com.caseintake.client.OpenAiProvider;
import com.caseintake.client.RecordingProvider;
import com.caseintake.client.ReplayProvider;
import com.caseintake.repository.FixtureStore;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Chooses where model answers come from. Only active for the "extract" and "replay" commands. */
@Configuration
@ConditionalOnProperty("app.mode")
public class PipelineConfiguration {

    @Bean
    @ConditionalOnProperty(name = "app.mode", havingValue = "replay")
    public LlmProvider replayProvider(PipelineProperties settings) {
        return new ReplayProvider(new FixtureStore(settings.fixtures()));
    }

    /** Another provider is one more case here and a change of pipeline.provider. */
    @Bean
    @ConditionalOnProperty(name = "app.mode", havingValue = "extract")
    public LlmProvider liveProvider(PipelineProperties settings) {
        var connection = new HttpLlmProvider.Settings(settings.baseUrl(), settings.model(), settings.apiKey(),
                settings.timeout(), settings.minInterval(), settings.maxTries(), settings.firstBackoff(),
                settings.temperature(), settings.reasoningEffort());
        LlmProvider live = switch (settings.provider()) {
            case "gemini" -> new GeminiProvider(connection, Thread::sleep);
            case "openai" -> new OpenAiProvider(connection, Thread::sleep);
            default -> throw new IllegalStateException("Unknown provider: " + settings.provider());
        };
        return new RecordingProvider(live, new FixtureStore(settings.fixtures()),
                settings.provider() + "/" + settings.model());
    }
}
