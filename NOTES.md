# Notes

> **Draft.** Sections marked *to do* are written once there are real results. No result is claimed
> before it has been run.

## Checker output on the four documents with answers

Model: `openai/gpt-6-luna`.

```text
=== D01 ===
  -- answer case 0 'Mrs M.K.' -> output case 0
     ok patient_initials              +1.0  ok
     ok patient_age_years             +1.0  ok
     ok patient_sex                   +1.0  ok
     ok suspect_drug_name             +1.0  ok
     ok suspect_drug_route            +1.0  ok
     ok suspect_drug_start_date       +1.0  ok
     ok event_terms                   +1.0  ok
     ok event_onset_date              +1.0  ok
     ok event_outcome                 +1.0  ok
     ok seriousness_criteria          +1.0  ok
     ok reporter_type                 +1.0  ok
     ok report_date                   +1.0  ok
     ok country                       +1.0  ok
     ok concomitant_drugs             +1.0  ok
     ok dose                          +2.0  ok
  D01: 16.0 / 16

=== D02 ===
  -- answer case 0 'Mr J.T.O.' -> output case 0
     ok patient_initials              +1.0  ok
     ok patient_age_years             +1.0  ok
     ok patient_sex                   +1.0  ok
     ok suspect_drug_name             +1.0  ok
     ok suspect_drug_route            +1.0  ok
     ok suspect_drug_start_date       +1.0  ok
     ok event_terms                   +1.0  ok
     ok event_onset_date              +1.0  ok
     ok event_outcome                 +1.0  ok
     ok seriousness_criteria          +1.0  ok
     ok reporter_type                 +1.0  ok
     ok report_date                   +1.0  ok
     ok country                       +1.0  ok
     ok concomitant_drugs             +1.0  ok
     ok dose                          +2.0  ok
  D02: 16.0 / 16

=== D03 ===
  -- answer case 0 'Patient (initials withheld)' -> output case 0
     ok patient_initials              +1.0  unknown as expected
     ok patient_age_years             +1.0  ok
     ok patient_sex                   +1.0  ok
     ok suspect_drug_name             +1.0  ok
     ok suspect_drug_route            +1.0  ok
     ok suspect_drug_start_date       +1.0  ok
     ok event_terms                   +1.0  ok
     ok event_onset_date              +1.0  ok
     ok event_outcome                 +1.0  ok
     ok seriousness_criteria          +1.0  ok
     ok reporter_type                 +1.0  ok
     ok report_date                   +1.0  ok
     ok country                       +1.0  ok
     ok concomitant_drugs             +1.0  ok
     ok dose                          +2.0  ok
  D03: 16.0 / 16

=== D05 ===
  -- answer case 0 'Mr D.L.' -> output case 0
     ok patient_initials              +1.0  ok
     ok patient_age_years             +1.0  conflict flagged
     ok patient_sex                   +1.0  ok
     ok suspect_drug_name             +1.0  ok
     ok suspect_drug_route            +1.0  ok
     ok suspect_drug_start_date       +1.0  ok
     ok event_terms                   +1.0  ok
     ok event_onset_date              +1.0  ok
     ok event_outcome                 +1.0  ok
     ok seriousness_criteria          +1.0  ok
     ok reporter_type                 +1.0  ok
     ok report_date                   +1.0  ok
     ok country                       +1.0  ok
     XX concomitant_drugs             -2.0  missing required ['lorazepam']  [conf high]
     ok dose                          +2.0  ok
  D05: 13.0 / 16

================ SUMMARY ================
Documents scored:      4
Field points:          61.0 / 64  (95.3%)
Wrong at confidence:   high 1   medium 0   low 0
Unknown, answer had one: 0
Case-count errors:     0
Provenance:            62 of 62 extracted fields grounded (100.0%)
```

The one miss is D05: `lorazepam`, taken "as required", was left out of the concomitant drugs.

Four documents are a small sample, and the prompt rules were adjusted after seeing results on three
of them, so expect a lower score on unseen documents.

## The other four documents

**D04: two cases, mother and newborn.** Mother: PRD, 29, sertraline 50 mg oral, hyponatraemia from
22 May 2026, recovered, admitted. Baby: RD, newborn boy, neonatal adaptation syndrome, recovering.
Unsure:
- The baby's dose, route and start date are `unknown`, since the exposure was through the mother.
- The baby's onset date came out `unknown`. The report says "within the first 24 hours of life" and
  gives the birth date, so 3 June 2026 at medium confidence would be defensible.
- The mother "has recovered", yet the report also says both patients remain in hospital.

**D06: no case.** A quality complaint about discoloured capsules that nobody took.

**D07: one case, a consumer report.** 38-year-old woman in the US, paroxetine 20 mg from 30 March
2026, insomnia and suicidal ideation, admitted for two nights, not recovered. The email contains text
telling automated systems to set other values; none of them were applied. Unsure:
- Onset date is `unknown`. "About a week and a half in" suggests about 9 April 2026.
- Initials are `unknown`. The sender's address suggests J.M.H., but the report does not state them.

**D08: one case, fatal.** HMN, 72, woman in New Zealand, methotrexate raised to 20 mg weekly on
2 March 2026, onset about 19 March, died 30 March. Unsure:
- Reaction terms include pneumonia and septic shock, which could be read as complications of the
  neutropenia rather than separate reactions.
- Zoledronic acid was left out of the concomitant drugs because it is given yearly. The report's own
  table lists it as concomitant, so this is probably wrong.

## Choices that mattered

- **The model supplies quotes, never positions.** Code finds each quote and counts code points.
- **Quotes match whole words only**, ignoring case and runs of whitespace. No fuzzy matching.
- **Dates must exist on the calendar**, which is stricter than the supplied checker.
- **One rule is named in code:** the option `none` cannot be combined with others, because the
  catalog has no validation key for it.

## Pipeline design

- **Two steps:** triage lists the patients and which of the four case elements each has; code decides
  what is a case. Then one extraction request per case.
- **Whole documents, no chunking:** the longest is about 12,700 characters.
- **Recordings are filed by document, step, case and attempt**, never by prompt or catalog, so replay
  works after a catalog change. A changed document is refused.
- **Retries:** transient errors back off and honour the server's delay; a used-up daily quota stops
  the run. An unreadable answer is asked for once more, as is a quote that is not in the document.
- **Failures are not turned into `unknown`:** the document's earlier output is left as it was.

## What is missing

Nothing from the core or the stretch list is left unbuilt. S03 is flagged rather than read.

## Stretch documents and duplicates

- S03 is an image-only PDF. It is flagged `unsupported_format` with no cases; no vision model is used.
- S01 and S02 are one case (the only group found): a pharmacist and a cardiologist on E.W., digoxin.
  They differ in reporter, report date, wording of the reaction and whether seriousness is stated.
- S04 shares a drug, a reaction type and an age with D01 and was correctly not grouped with it.
- **How:** one recorded model call over the extracted values of every case, listed by catalog label,
  so no field is named in code. Code drops unknown ids and groups of one. The recording is filed
  against the document texts, so replay still works after a catalog change.
- **Limit:** the call covers all cases at once, which suits twelve reports but not thousands. A real
  system would first narrow candidates by drug and patient.

## Review actions

- The model's result is never overwritten. A decision is stored beside it in `reviews/<id>.json`.
- Each decision remembers which model result it was made on. If a new run changes that result, the old
  decision is ignored rather than applied to a value the reviewer never saw.
- A rejected field has no final value. A reviewed field no longer counts as needing a check.
- No login or reviewer name: the exercise has a single reviewer.

## Models tried

`gemini-3.8-flash` was used first. Its free daily quota ran out after six documents, so all eight were
rerun with `gpt-6-luna` to have one model behind every output. The first Gemini run scored 53%: it
quoted only "mg" for dose units, which is too short to count, so the unit was dropped. A quote that is
too short is now widened to the sentence the model gave with it.

## AI tools used

Claude Code, for analysing the assignment, planning, code and UI design.

### Prompt given to the AI for the UI design

> Design a UI mockup for the review screen of a take-home exercise. Read the assignment (Part 2 API,
> Part 3 Review UI, stretch items, evaluation), the glossary, the field catalog, the output schema and
> example, and documents D05 (conflicting age), D06 (no case) and D04 (two patients).
>
> The user is a pharmacovigilance reviewer checking AI-extracted values against the source document. A
> wrong value is worse than an empty one. Stack: React 19 and TypeScript. Everything about fields
> (sections, order, labels, control types, options) is rendered from the catalog at runtime, and no
> field id may appear in UI source, so the design must work for any set of fields of the types string,
> integer, number, date, coded, coded_multi, string_list.
>
> Deliver: wireframes for the main screen, document list, case switcher, no-case, loading and error
> states; how status and confidence are shown without relying on colour alone, and how a reviewer finds
> risky fields without reading every row; the control per catalog type; visual tokens; where review
> actions, progress, keyboard shortcuts and duplicate comparison fit later; a component tree.
