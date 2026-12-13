package com.caseintake.cli;

import com.caseintake.llm.provider.HttpLlmProvider;
import com.caseintake.llm.LlmProvider;
import com.caseintake.llm.provider.FixtureStore;
import com.caseintake.llm.provider.RecordingProvider;
import com.caseintake.llm.provider.GeminiProvider;
import com.caseintake.llm.provider.OpenAiProvider;
import com.caseintake.llm.provider.ReplayProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Chooses where model answers come from. Only active for the "extract" and "replay" commands. */
@Configuration
@ConditionalOnProperty("app.mode")
class PipelineConfiguration {

    @Bean
    @ConditionalOnProperty(name = "app.mode", havingValue = "replay")
    LlmProvider replayProvider(PipelineProperties settings) {
        return new ReplayProvider(new FixtureStore(settings.fixtures()));
    }

    /** Another provider is one more case here and a change of pipeline.provider. */
    @Bean
    @ConditionalOnProperty(name = "app.mode", havingValue = "extract")
    LlmProvider liveProvider(PipelineProperties settings) {
        var connection = new HttpLlmProvider.Settings(settings.baseUrl(), settings.model(), settings.apiKey(),
                settings.timeout(), settings.minInterval(), settings.maxTries(), settings.firstBackoff());
        LlmProvider live = switch (settings.provider()) {
            case "gemini" -> new GeminiProvider(connection, Thread::sleep);
            case "openai" -> new OpenAiProvider(connection, Thread::sleep);
            default -> throw new IllegalStateException("Unknown provider: " + settings.provider());
        };
        return new RecordingProvider(live, new FixtureStore(settings.fixtures()),
                settings.provider() + "/" + settings.model());
    }
}
