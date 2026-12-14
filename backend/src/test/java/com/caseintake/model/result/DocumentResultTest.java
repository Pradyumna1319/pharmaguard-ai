package com.caseintake.model.result;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.caseintake.RepositoryFiles;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.IntNode;
import java.io.IOException;
import java.util.List;
import org.junit.jupiter.api.Test;

public class DocumentResultTest {

    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    public void readsAndWritesTheSuppliedExampleWithoutChangingIt() throws IOException {
        var file = RepositoryFiles.path("schema/EXAMPLE-output-D01.json").toFile();

        DocumentResult result = mapper.readValue(file, DocumentResult.class);

        assertThat(mapper.readTree(mapper.writeValueAsString(result))).isEqualTo(mapper.readTree(file));
    }

    @Test
    public void refusesAValueWithoutEvidence() {
        assertThatThrownBy(() -> FieldResult.extracted(IntNode.valueOf(1), Confidence.HIGH, List.of(), null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    public void canOnlyLowerConfidence() {
        assertThat(Confidence.HIGH.atMost(Confidence.MEDIUM)).isEqualTo(Confidence.MEDIUM);
        assertThat(Confidence.LOW.atMost(Confidence.MEDIUM)).isEqualTo(Confidence.LOW);
    }
}
