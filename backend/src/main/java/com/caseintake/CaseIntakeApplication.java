package com.caseintake;

import com.caseintake.config.PipelineProperties;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

/** One program, two uses: "extract" or "replay" run the pipeline and exit; otherwise it serves the API. */
@SpringBootApplication
@EnableConfigurationProperties(PipelineProperties.class)
public class CaseIntakeApplication {

    private static final Set<String> COMMANDS = Set.of("extract", "replay");

    public static void main(String[] args) {
        SpringApplication application = new SpringApplication(CaseIntakeApplication.class);
        if (args.length == 0 || !COMMANDS.contains(args[0])) {
            application.run(args);
            return;
        }
        List<String> options = new ArrayList<>(List.of(args).subList(1, args.length));
        options.add("--app.mode=" + args[0]);
        application.setWebApplicationType(WebApplicationType.NONE);
        System.exit(SpringApplication.exit(application.run(options.toArray(String[]::new))));
    }
}
