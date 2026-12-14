package com.caseintake.validation;

import static org.assertj.core.api.Assertions.assertThat;

import com.caseintake.RepositoryFiles;
import com.caseintake.model.result.Provenance;
import com.caseintake.repository.DocumentReader;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import org.junit.jupiter.api.Test;

public class QuoteLocatorTest {

    private final QuoteLocator locator = new QuoteLocator();

    @Test
    public void findsAnExactQuote() {
        assertThat(find("Age: 54 years", "54 years")).isEqualTo(new Provenance("54 years", 5, 13));
    }

    @Test
    public void ignoresCaseAndLineBreaksButReturnsTheDocumentsOwnText() {
        assertThat(find("She was\n  Admitted today.", "she was admitted"))
                .isEqualTo(new Provenance("She was\n  Admitted", 0, 18));
    }

    @Test
    public void treatsTypographicApostrophesAndDashesAsPlainOnes() {
        assertThat(find("the patient\u2019s rash \u2013 severe", "patient's rash - severe"))
                .isEqualTo(new Provenance("patient\u2019s rash \u2013 severe", 4, 27));
    }

    @Test
    public void refusesARewordedQuote() {
        assertThat(locator.locate("Leeds, United Kingdom", "Leeds, UK", null)).isEmpty();
    }

    @Test
    public void doesNotMatchInsideAWord() {
        assertThat(find("female or male", "male").start()).isEqualTo(10);
        assertThat(locator.locate("female", "male", null)).isEmpty();
    }

    @Test
    public void refusesAQuoteTooShortToBeEvidence() {
        assertThat(locator.locate("Age: 54.", "54.", null)).isEmpty();
    }

    @Test
    public void widensATooShortQuoteToItsContext() {
        var match = locator.locate("Take 5 mL daily.", "mL", "Take 5 mL daily").orElseThrow();

        assertThat(match.provenance()).isEqualTo(new Provenance("Take 5 mL daily", 0, 15));
    }

    @Test
    public void doesNotWidenToContextThatIsAbsentOrDoesNotHoldTheQuote() {
        assertThat(locator.locate("Take 5 mL daily.", "mL", "Take 9 mL daily")).isEmpty();
        assertThat(locator.locate("Take 5 mL daily.", "IU", "Take 5 mL daily")).isEmpty();
    }

    @Test
    public void usesTheContextToChooseBetweenRepeats() {
        String text = "Dose 20 mg before. Now dose 20 mg daily.";

        var match = locator.locate(text, "20 mg", "Now dose 20 mg daily").orElseThrow();

        assertThat(match.provenance().start()).isEqualTo(28);
        assertThat(match.ambiguous()).isFalse();
    }

    @Test
    public void saysWhenARepeatCannotBeResolved() {
        assertThat(locator.locate("20 mg then 20 mg", "20 mg", null).orElseThrow().ambiguous()).isTrue();
    }

    @Test
    public void countsCodePointsNotJavaChars() {
        // the emoji is one code point but two Java chars
        assertThat(find("\uD83D\uDE00 rash", "rash")).isEqualTo(new Provenance("rash", 2, 6));
    }

    @Test
    public void reproducesEveryPositionInTheSuppliedExample() throws IOException {
        String text = new DocumentReader().read(RepositoryFiles.path("documents/D01.txt")).text();
        JsonNode fields = new ObjectMapper()
                .readTree(RepositoryFiles.path("schema/EXAMPLE-output-D01.json").toFile())
                .at("/cases/0/fields");

        fields.forEach(field -> field.path("provenance").forEach(expected -> {
            Provenance actual = find(text, expected.path("quote").asText());
            assertThat(actual.start()).isEqualTo(expected.path("start").asInt());
            assertThat(actual.end()).isEqualTo(expected.path("end").asInt());
        }));
    }

    private Provenance find(String text, String quote) {
        return locator.locate(text, quote, null).orElseThrow().provenance();
    }
}
