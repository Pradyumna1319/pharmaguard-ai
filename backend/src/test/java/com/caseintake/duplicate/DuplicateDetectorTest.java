package com.caseintake.duplicate;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class DuplicateDetectorTest {

    @Test
    void dropsUnknownDocumentsAndGroupsOfOne() {
        var report = new DuplicateReport(List.of(
                new DuplicateReport.Group(List.of("B", "A", "A"), "certain", "same"),
                new DuplicateReport.Group(List.of("C", "Z"), "high", "invented id")));

        var cleaned = DuplicateDetector.removeInvalidGroups(report, Set.of("A", "B", "C"));

        assertThat(cleaned.groups()).containsExactly(
                new DuplicateReport.Group(List.of("A", "B"), "low", "same"));
    }
}
