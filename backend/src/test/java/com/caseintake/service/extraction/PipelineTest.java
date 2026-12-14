package com.caseintake.service.extraction;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.caseintake.RepositoryFiles;
import com.caseintake.client.LlmProvider;
import com.caseintake.client.RecordingProvider;
import com.caseintake.client.ReplayProvider;
import com.caseintake.exception.LlmException;
import com.caseintake.model.catalog.FieldCatalog;
import com.caseintake.model.document.SourceDocument;
import com.caseintake.model.llm.LlmRequest;
import com.caseintake.model.llm.LlmResponse;
import com.caseintake.model.result.Confidence;
import com.caseintake.model.result.DocumentResult;
import com.caseintake.model.result.FieldResult;
import com.caseintake.model.result.FieldStatus;
import com.caseintake.repository.CatalogLoader;
import com.caseintake.repository.FixtureStore;
import com.caseintake.repository.OutputWriter;
import com.caseintake.validation.QuoteLocator;
import com.caseintake.validation.ValueValidator;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

/** A made-up catalog and report: nothing here depends on the supplied documents. */
@ExtendWith(OutputCaptureExtension.class)
public class PipelineTest {

    private static final String TEXT = "Report. Ann was 40. She took pills and got a rash. Weight 70 kilos.";
    private static final String MODEL = "test/model";

    private static final String ONE_PATIENT = """
            {"patients":[{"label":"Ann","description":"the woman","identifiable":true,"reporter":true,
              "suspectDrug":true,"adverseEvent":true}]}""";
    private static final String AGE = """
            "years":{"status":"extracted","value":40.0,"confidence":"high","derived":true,
              "quotes":[{"quote":"Ann was 40","context":""}]}""";
    private static final String SIGNS_BADLY_QUOTED = """
            "signs":{"status":"extracted","value":["rash"],"confidence":"high",
              "quotes":[{"quote":"developed a rash","context":""}]}""";
    private static final String SIGNS = """
            "signs":{"status":"extracted","value":["rash"],"confidence":"high",
              "quotes":[{"quote":"got a rash","context":""}]}""";

    private final ExtractionPipeline pipeline = new ExtractionPipeline(new PromptBuilder(), new ResponseSchemas(),
            new CaseDetector(), new FieldResultBuilder(new ValueValidator(), new QuoteLocator()));
    private final SourceDocument document = new SourceDocument("X1", TEXT, "hash-of-x1-document");

    @TempDir
    Path folder;

    private FieldCatalog catalog;

    @BeforeEach
    public void loadCatalog() throws IOException {
        catalog = catalog("");
    }

    @Test
    public void checksTheAnswerAndAsksAgainForAQuoteThatIsNotThere() {
        var model = new Scripted(ONE_PATIENT, fields(AGE, SIGNS_BADLY_QUOTED), fields(SIGNS));

        DocumentResult result = pipeline.extractDocument(document, catalog, model);

        FieldResult age = result.cases().get(0).fields().get("years");
        assertThat(age.value().isIntegralNumber()).isTrue();
        assertThat(age.confidence()).isEqualTo(Confidence.MEDIUM);
        FieldResult signs = result.cases().get(0).fields().get("signs");
        assertThat(signs.provenance().get(0).quote()).isEqualTo("got a rash");
        assertThat(model.requests).hasSize(3);
        assertThat(model.requests.get(2).system()).contains("- signs:").doesNotContain("- years:");
        // the fixed rules and field list go first, so the provider can reuse them; only the user part varies
        assertThat(model.requests.get(1).system()).contains("- years:").doesNotContain("Ann");
        assertThat(model.requests.get(1).prompt()).contains("Ann - the woman").doesNotContain("- years:");
    }

    @Test
    public void tellsTheModelWhoCountsAsAReporter() {
        var model = new Scripted(ONE_PATIENT, fields(AGE, SIGNS));

        pipeline.extractDocument(document, catalog, model);

        assertThat(model.requests.get(0).prompt()).contains("wrote, signed or sent the report");
    }

    @Test
    public void tellsTheModelNotToCopyAnotherPersonsDetails() {
        var model = new Scripted(ONE_PATIENT, fields(AGE, SIGNS));

        pipeline.extractDocument(document, catalog, model);

        assertThat(model.requests.get(1).system()).contains("Never copy a detail that belongs to another person");
    }

    @Test
    public void reportsUnknownWhenTheQuoteNeverTurnsUp() {
        var model = new Scripted(ONE_PATIENT, fields(AGE, SIGNS_BADLY_QUOTED), fields(SIGNS_BADLY_QUOTED));

        FieldResult signs = pipeline.extractDocument(document, catalog, model).cases().get(0).fields().get("signs");

        assertThat(signs.status()).isEqualTo(FieldStatus.UNKNOWN);
        assertThat(signs.note()).contains("quote");
    }

    @Test
    public void rejectsAValueThatBreaksTheCatalog() {
        String tooOld = AGE.replace("40.0", "400");
        var model = new Scripted(ONE_PATIENT, fields(tooOld, SIGNS));

        FieldResult age = pipeline.extractDocument(document, catalog, model).cases().get(0).fields().get("years");

        assertThat(age.status()).isEqualTo(FieldStatus.UNKNOWN);
        assertThat(age.note()).contains("maximum");
    }

    @Test
    public void lowersConfidenceWhenTheQuotedPlaceIsUncertain() {
        var repeated = new SourceDocument("X1", "Ann was 40. She got a rash. Ann was 40.", "hash-of-x1-document");
        String age = """
                "years":{"status":"extracted","value":40,"confidence":"high",
                  "quotes":[{"quote":"Ann was 40","context":"%s"}]}""";

        FieldResult unsure = pipeline.extractDocument(repeated, catalog, new Scripted(ONE_PATIENT,
                fields(age.formatted(""), SIGNS))).cases().get(0).fields().get("years");
        FieldResult settled = pipeline.extractDocument(repeated, catalog, new Scripted(ONE_PATIENT,
                fields(age.formatted("rash. Ann was 40"), SIGNS))).cases().get(0).fields().get("years");

        assertThat(unsure.confidence()).isEqualTo(Confidence.MEDIUM);
        assertThat(unsure.note()).contains("more than once");
        assertThat(settled.confidence()).isEqualTo(Confidence.HIGH);
        assertThat(settled.provenance().get(0).start()).isEqualTo(28);
        assertThat(settled.note()).isNull();
    }

    @Test
    public void neverCallsAWorkedOutDateHigh() throws IOException {
        var report = new SourceDocument("X1", "On 2 March 2026 she began. Rash that same evening.",
                "hash-of-x1-document");
        FieldCatalog dates = catalog("""
                ,{"id":"began","label":"Began","section":"s","type":"date"}
                ,{"id":"rash","label":"Rash","section":"s","type":"date"}""");
        String answers = """
                "began":{"status":"extracted","value":"2026-03-02","confidence":"high",
                  "quotes":[{"quote":"On 2 March 2026 she began","context":""}]},
                "rash":{"status":"extracted","value":"2026-03-02","confidence":"high",
                  "quotes":[{"quote":"Rash that same evening","context":""}]}""";

        var fields = pipeline.extractDocument(report, dates, new Scripted(ONE_PATIENT, fields(answers)))
                .cases().get(0).fields();

        assertThat(fields.get("began").confidence()).isEqualTo(Confidence.HIGH);
        assertThat(fields.get("rash").confidence()).isEqualTo(Confidence.MEDIUM);
        assertThat(fields.get("rash").note()).contains("worked out");
    }

    @Test
    public void createsNoCaseWhenAnElementIsMissing() {
        var model = new Scripted(ONE_PATIENT.replace("\"reporter\":true", "\"reporter\":false"));

        DocumentResult result = pipeline.extractDocument(document, catalog, model);

        assertThat(result.cases()).isEmpty();
        assertThat(result.flags()).containsExactly("missing_reporter");
    }

    @Test
    public void asksAgainWhenAnAnswerCannotBeRead() {
        var model = new Scripted("not json", "{\"patients\":[]}");

        DocumentResult result = pipeline.extractDocument(document, catalog, model);

        assertThat(result.flags()).containsExactly("no_adverse_event");
        assertThat(model.requests).hasSize(2);
    }

    @Test
    public void replayGivesTheSameResultAndSurvivesACatalogChange() throws IOException {
        var store = new FixtureStore(folder.resolve("fixtures"));
        var live = new Scripted(ONE_PATIENT, fields(AGE, SIGNS_BADLY_QUOTED), fields(SIGNS));
        DocumentResult recorded = pipeline.extractDocument(document, catalog, new RecordingProvider(live, store, MODEL));

        assertThat(pipeline.extractDocument(document, catalog, new ReplayProvider(store))).isEqualTo(recorded);

        FieldCatalog changed = catalog("""
                ,{"id":"weight","label":"Weight","section":"s","type":"number"}""");
        var fields = pipeline.extractDocument(document, changed, new ReplayProvider(store)).cases().get(0).fields();
        assertThat(fields.get("weight").status()).isEqualTo(FieldStatus.UNKNOWN);
        assertThat(fields.get("weight").note()).contains("recorded");
        assertThat(fields.get("years").status()).isEqualTo(FieldStatus.EXTRACTED);
    }

    @Test
    public void reusesARecordingInsteadOfCallingTheModelAgain() {
        var store = new FixtureStore(folder.resolve("fixtures"));
        var first = new Scripted(ONE_PATIENT, fields(AGE, SIGNS));
        pipeline.extractDocument(document, catalog, new RecordingProvider(first, store, MODEL));
        var second = new Scripted();

        pipeline.extractDocument(document, catalog, new RecordingProvider(second, store, MODEL));

        assertThat(second.requests).isEmpty();
    }

    @Test
    public void refusesRecordingsOfADocumentThatHasChanged() {
        var store = new FixtureStore(folder.resolve("fixtures"));
        pipeline.extractDocument(document, catalog,
                new RecordingProvider(new Scripted("{\"patients\":[]}"), store, MODEL));
        var edited = new SourceDocument("X1", TEXT + " More.", "another-hash-altogether");

        assertThatThrownBy(() -> pipeline.extractDocument(edited, catalog, new ReplayProvider(store)))
                .isInstanceOf(LlmException.class).hasMessageContaining("changed");
    }

    @Test
    public void failsClearlyWhenNothingWasRecorded() {
        var replay = new ReplayProvider(new FixtureStore(folder.resolve("empty")));

        assertThatThrownBy(() -> pipeline.extractDocument(document, catalog, replay))
                .isInstanceOf(LlmException.class).hasMessageContaining("No recording");
    }

    @Test
    public void writesOutputThatFollowsTheSuppliedSchema() throws IOException {
        DocumentResult result = pipeline.extractDocument(document, catalog,
                new Scripted(ONE_PATIENT, fields(AGE, SIGNS)));

        new OutputWriter(folder, RepositoryFiles.path("schema/extraction.schema.json")).write(result);

        assertThat(Files.readString(folder.resolve("X1.json"))).contains("\"document_id\"").doesNotContain("\r");
    }

    @Test
    public void keepsDocumentTextValuesAndPatientNamesOutOfTheLogs(CapturedOutput logs) {
        var store = new FixtureStore(folder.resolve("fixtures"));
        var live = new Scripted("not json: Ann was 40", ONE_PATIENT, fields(AGE, SIGNS_BADLY_QUOTED), fields(SIGNS));

        pipeline.extractDocument(document, catalog, new RecordingProvider(live, store, MODEL));

        assertThat(logs).contains("asking again for quotes of [signs]").contains("not valid JSON")
                .doesNotContain("Ann").doesNotContain("got a rash").doesNotContain("the woman");
    }

    private static String fields(String... answers) {
        return "{\"fields\":{" + String.join(",", answers) + "}}";
    }

    private FieldCatalog catalog(String extraField) throws IOException {
        Path file = folder.resolve("catalog.json");
        Files.writeString(file, """
                {"catalog_version":"t","sections":[{"id":"s","label":"S"}],"fields":[
                  {"id":"years","label":"Years","section":"s","type":"integer","validation":{"max":120}},
                  {"id":"signs","label":"Signs","section":"s","type":"string_list"}%s]}""".formatted(extraField));
        return new CatalogLoader().load(file);
    }

    /** Plays back prepared answers in order and remembers what was asked. */
    private static final class Scripted implements LlmProvider {

        private final Deque<String> answers;
        private final List<LlmRequest> requests = new ArrayList<>();

        Scripted(String... answers) {
            this.answers = new ArrayDeque<>(List.of(answers));
        }

        @Override
        public Optional<LlmResponse> complete(LlmRequest request) {
            requests.add(request);
            return Optional.of(new LlmResponse(MODEL, answers.removeFirst(), "{}"));
        }
    }
}
