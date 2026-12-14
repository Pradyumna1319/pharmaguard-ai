package com.caseintake.service.extraction;

import com.caseintake.dto.ModelAnswers;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Component;

/** Applies the four-element rule and derives the document flags. The model only reports what it saw. */
@Component
public class CaseDetector {

    public record Detection(List<ModelAnswers.Patient> cases, List<String> flags) {
    }

    public Detection detect(List<ModelAnswers.Patient> patients) {
        List<ModelAnswers.Patient> cases = patients.stream()
                .filter(p -> p.identifiable() && p.reporter() && p.suspectDrug() && p.adverseEvent())
                .toList();
        Set<String> flags = new LinkedHashSet<>();
        if (cases.size() > 1) {
            flags.add("multiple_patients");
        }
        if (patients.stream().noneMatch(ModelAnswers.Patient::adverseEvent)) {
            flags.add("no_adverse_event");
        } else if (cases.isEmpty()) {
            patients.forEach(p -> {
                if (!p.identifiable()) {
                    flags.add("missing_patient");
                }
                if (!p.reporter()) {
                    flags.add("missing_reporter");
                }
                if (!p.suspectDrug()) {
                    flags.add("missing_suspect_drug");
                }
            });
        }
        return new Detection(cases, new ArrayList<>(flags));
    }
}
