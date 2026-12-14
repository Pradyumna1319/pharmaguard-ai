package com.caseintake.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.caseintake.RepositoryFiles;
import com.caseintake.service.DocumentService;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@SpringBootTest
@AutoConfigureMockMvc
public class ApiTest {

    @Autowired
    private MockMvc mvc;

    /** The supplied documents, with the supplied example as the only output. */
    @DynamicPropertySource
    public static void paths(DynamicPropertyRegistry registry) {
        try {
            Path output = Files.createTempDirectory("out");
            // one field is made unknown, to check what may be done with it
            var mapper = new ObjectMapper();
            var example = mapper.readTree(RepositoryFiles.path("schema/EXAMPLE-output-D01.json").toFile());
            ((ObjectNode) example.at("/cases/0/fields")).putObject("event_outcome").put("status", "unknown");
            mapper.writeValue(output.resolve("D01.json").toFile(), example);
            Files.writeString(output.resolve("D03.json"), "{ half a file");
            registry.add("pipeline.output", output::toString);
            Path reviews = Files.createTempDirectory("reviews");
            registry.add("pipeline.reviews", reviews::toString);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        registry.add("pipeline.catalog", () -> RepositoryFiles.frozenCatalog().toString());
        registry.add("pipeline.documents", () -> RepositoryFiles.path("documents").toString());
    }

    @Test
    public void servesTheCatalog() throws Exception {
        mvc.perform(get("/api/catalog")).andExpect(status().isOk()).andExpect(jsonPath("$.fields.length()").value(16));
    }

    @Test
    public void listsDocumentsWithAndWithoutOutput() throws Exception {
        mvc.perform(get("/api/documents"))
                .andExpect(jsonPath("$.length()").value(8))
                .andExpect(jsonPath("$[0].caseCount").value(1))
                .andExpect(jsonPath("$[1].caseCount").isEmpty());
    }

    @Test
    public void oneDamagedOutputDoesNotHideTheOtherDocuments() throws Exception {
        mvc.perform(get("/api/documents"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].caseCount").value(1))
                .andExpect(jsonPath("$[2].flags[0]").value("output_unreadable"));
        mvc.perform(get("/api/documents/D03")).andExpect(status().isInternalServerError());
    }

    @Test
    public void servesTextAndOutputOfADocument() throws Exception {
        mvc.perform(get("/api/documents/D01"))
                .andExpect(jsonPath("$.text").isNotEmpty())
                .andExpect(jsonPath("$.output.cases[0].fields.country.value").value("GB"));
    }

    @Test
    public void saysWhenADocumentDoesNotExist() throws Exception {
        mvc.perform(get("/api/documents/D99")).andExpect(status().isNotFound());
        mvc.perform(get("/api/documents/..")).andExpect(status().is4xxClientError());
    }

    @Test
    public void recordsDecisionsWithoutTouchingTheModelValue() throws Exception {
        review("country", "{\"action\":\"edit\",\"value\":\"IE\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reviews['0'].country.value").value("IE"))
                .andExpect(jsonPath("$.output.cases[0].fields.country.value").value("GB"));
        review("patient_sex", "{\"action\":\"accept\"}").andExpect(status().isOk());
        mvc.perform(get("/api/documents")).andExpect(jsonPath("$[0].reviewed").value(2))
                .andExpect(jsonPath("$[0].reviewable").value(16));

        review("country", "{\"action\":\"reset\"}").andExpect(jsonPath("$.reviews['0'].country").doesNotExist());
        review("patient_sex", "{\"action\":\"reset\"}").andExpect(status().isOk());
    }

    @Test
    public void refusesAnEditThatBreaksTheCatalog() throws Exception {
        review("patient_age_years", "{\"action\":\"edit\",\"value\":200}").andExpect(status().isBadRequest());
        review("patient_age_years", "{\"action\":\"edit\"}").andExpect(status().isBadRequest());
        review("patient_age_years", "{\"action\":\"explode\"}").andExpect(status().isBadRequest());
        review("no_such_field", "{\"action\":\"accept\"}").andExpect(status().isNotFound());
        review("event_outcome", "{\"action\":\"reject\"}").andExpect(status().isBadRequest());
    }

    private ResultActions review(String field, String body) throws Exception {
        return mvc.perform(patch("/api/documents/D01/cases/0/fields/" + field)
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    @Test
    public void answersMalformedRequestsWithAClearStatusNotAServerError() throws Exception {
        mvc.perform(patch("/api/documents/D01/cases/abc/fields/country")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"action\":\"accept\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(patch("/api/documents/D01/cases/0/fields/country")
                        .contentType(MediaType.APPLICATION_JSON).content("{not json"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/nothing-here")).andExpect(status().isNotFound());
        mvc.perform(patch("/api/documents")).andExpect(status().isMethodNotAllowed());
    }

    @Test
    public void takesTheTitleFromTheSubjectOrTheFirstLine() {
        assertThat(DocumentService.titleOf("From: a\nSubject: Complaint\n")).isEqualTo("Complaint");
        assertThat(DocumentService.titleOf("\n  A HEADING\nmore")).isEqualTo("A HEADING");
    }
}
