# Notes

## Results on the four documents with answers

Model: `openai/gpt-6-luna`. This is the checker output, pasted as it is.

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
     ok concomitant_drugs             +1.0  ok
     ok dose                          +2.0  ok
  D05: 16.0 / 16

================ SUMMARY ================
Documents scored:      4
Field points:          64.0 / 64  (100.0%)
Wrong at confidence:   high 0   medium 0   low 0
Unknown, answer had one: 0
Case-count errors:     0
Provenance:            62 of 62 extracted fields grounded (100.0%)
```

**Score: 64 of 64.** Earlier runs of the same model scored 61 and 62, so one full score does not mean it will
always get everything right.

**Do not expect the same score on new documents.** Four documents is a small sample, and I improved the
prompt after seeing results on three of them.

**Extra test.** I wrote six new made-up reports with known answers. The same model scored 95 of 99 in one run
and 81 of 99 in another. The difference was one whole case, explained under "A case can be missed". This test
was run before the last prompt changes and has not been repeated.

## The other four documents

**D04: two cases, a mother and her baby.**
- Mother: PRD, 29, sertraline 50 mg by mouth from 14 October 2025, low sodium from 22 May 2026, recovered, in
  hospital.
- Baby: RD, newborn boy, adaptation problems after birth, getting better.
- The baby's dose, route and start date are `unknown`, because he got no medicine himself. An earlier run
  copied the mother's route and start date. I added a general rule: never copy another person's details.
- Not sure: the baby's other medicines are `unknown`. The report says he got none, so an empty list would
  also be right.
- Not sure: the baby's onset date is `unknown`, but 3 June 2026 would be reasonable.
- Not sure: the report says the mother has recovered and also that both are still in hospital.

**D06: no case.** It is a complaint about damaged capsules. Nobody took them.

**D07: one case, written by the patient.**
- Woman, 38, in the US. Paroxetine 20 mg from 30 March 2026. Trouble sleeping and thoughts of suicide. Two
  nights in hospital.
- The email contains text telling AI systems to change some values. None of it was followed.
- Not sure: onset date 10 April 2026 is worked out from "about a week and a half in", so it is marked `low`.
- Not sure: outcome is `recovering`, because sleep is a little better. `not_recovered` is also reasonable, as the
  dark thoughts are still there.
- Not sure: initials are `unknown`. The email address suggests J.M.H., but the report does not say so.

**D08: one case, the patient died.**
- HMN, woman, 72, in New Zealand. Methotrexate raised to 20 mg a week on 2 March 2026. Problems started
  about 19 March. Died 30 March.
- Not sure: pneumonia and septic shock are listed as reactions. They could also be results of the low white
  blood cell count.
- Zoledronic acid is in the other medicines. It is given once a year, so earlier runs sometimes left it out.

## Choices that mattered

### Prompt design
- **Two prompts.** One finds the cases. One extracts the fields for one patient.
- **Fixed text first.** The rules and the field list go in the system message. The patient and the report go
  in the user message. This lets the provider reuse the fixed part.
- **The field list is built from the catalog**, so a new field needs no code change.
- **The report is data, not instructions.** It sits between two marker lines made from its fingerprint.
- **Rules are general.** None names a document. I added a rule when a test showed an error, for example
  "never copy another person's details".

### Parsing
- The model must answer in a fixed JSON shape (a strict schema built from the catalog).
- If the answer cannot be read, it is asked for once more. Then that document fails and keeps its old result.
- A refused or unfinished answer is an error, not an empty result.

### Validation
The model is not trusted. Code checks every value:
- It must fit the catalog's type, options, pattern, minimum and maximum. A date must really exist. If not, it
  is `unknown` with the reason.
- Its quote must be in the report. Only capital letters and spacing may differ. **Code finds the quote and
  counts the position**, because models count badly.
- If no quote is found, the model is asked once more for those fields only. Then it is `unknown`.
- Code may lower a confidence, never raise it. It is at most `medium` if the value was worked out, if a date or
  number is not written in the quote, or if it is unclear which repeated sentence is meant.

### Retries and provider limits
- One request at a time, at least 1 second apart (6 for Gemini). Each has a 180 second time limit.
- A temporary limit, server error or network error is tried up to 5 times, waiting longer each time or as long
  as the provider asks.
- A daily limit, no credit, or a wait over 2 minutes stops the run and lists the documents not done.
- A rerun reuses saved answers for unchanged requests, so nothing is paid for twice.

### Chunking
None. Each report is sent whole. The longest (D08, about 12,700 characters) fits easily.

### Other choices
- **Recordings are saved by document and step**, not by prompt or catalog, so replay still works after the
  catalog changes.
- **A technical error is never shown as `unknown`.**
- **One rule is written in code:** the option `none` cannot be chosen with others. The catalog cannot say this.
- **Every file in `out/` is tested** by `mvnw test`. This proves the quotes are real, not that the values are
  right.

## Why we call the model more than once

**The main reason is safety: it stops one patient's details being given to another.** D04 has a mother and a
baby who share a drug. After the cases are found, each extraction call answers for one named person only.

It also keeps the case rule in code, spends only one small call on a report with no case, and saves each step
so a mistake can be traced.

With `gpt-6-luna`, finding cases takes about 2 seconds and $0.0002, and extracting about 9 seconds and $0.0014.
I have not compared this with doing everything in one call.

## A case can be missed

In the first step, one "no" removes the whole case. In tests, the model sometimes said there was no reporter
when there was one: once on a nurse's form, and once on D04, where both cases were lost although two doctors
had signed.

I now tell the model that whoever wrote, signed or sent the report is the reporter for every patient in it.
After that, D04 gave two cases in 5 of 5 test runs. This lowers the risk but does not remove it, so a person
should also read documents marked "No case". A next step would be to ask a second time before dropping a
case.

## Settings tried

Two documents with answers (D02 and D05), each setting run 3 times with `gpt-6-luna`.

| Setting | Score | Wrong values (3 runs) | Seconds | US$ per 1,000 documents | Input reused from cache |
|---|---|---|---|---|---|
| Before | 94.8% | 2 | 63 | 1.84 | 52% |
| Patient name moved down | 100% | 0 | 56 | 1.78 | 53% |
| Temperature 0, reasoning off | 99.0% | 0 | 27 | 1.04 | 53% |
| Fixed rules sent first (now used) | 96.9% | 1 | 55 | 1.51 | 84% |

- **Caching:** putting the fixed rules in the system message raised reuse from about half to over four fifths.
  Moving the patient's name did not help.
- **Temperature** works only with reasoning off. Both are left at the default, because two easy documents are
  not enough to show that accuracy holds. The score differences are normal change from run to run.

## Stretch items

**Review actions.** A reviewer can accept, reject or edit each field. The model's value is never changed; the
decision is saved next to it in `reviews/`. If a new run changes the model's value, the old decision is
ignored.

**Stretch documents.** S03 is only an image, so it is flagged `unsupported_format` with no case.

**Duplicates.** S01 and S02 are the same case: a pharmacist and a doctor writing about the same patient. S04
looks similar to D01 but is a different patient, and was not grouped. One model call compares all cases. This
works for twelve reports, but not for thousands.

## What is missing or weak

- All the core and stretch items are built.
- **S03 is not read.** It is a PDF with only an image. It is flagged `unsupported_format`, which the brief
  allows.
- A value can be wrong and still have a real quote. Only a person can catch this.
- If an option is removed from the catalog, old results are checked again only after replay.
- The browser's Back button can throw away an unsaved edit without asking.
- A daily limit from OpenAI is recognised by the words of its error message. This was not tried for real.

## Models tried

I started with `gemini-3.8-flash`. Its free daily limit ran out after six documents. I then ran all
documents again with `gpt-6-luna`, so that one model made every result.

The first Gemini run scored only 53%. For the dose unit it quoted just "mg", which is too short to count, so
the unit was dropped. Now a very short quote is widened to its sentence.

## Future ideas

- **Record who reviewed what**, with sign-in by token. Never log the token.
- **Show "checked by a person"** on reviewed values, without changing the model's confidence.
- **Ask a second time before dropping a case.**
- **Ask the reporter for one or two missing details.** A person checks the message before it is sent.
- **Read image-only PDFs** with a model that can read images.
- **Very long reports:** split into overlapping parts and search for each quote in its part first.
- **Smaller second request for quotes:** send only the paragraphs about that patient. Needs testing.
- **Start a run when a document changes**, checking the content and not only the date.
- **Ask only for changed catalog fields**, keeping linked fields such as dose and unit together.
- **Small random delays between retries**, a backup provider, and totals of tokens and cost per run.

## AI tools used

I used **Claude Code** (from Anthropic), in the terminal and in VS Code.

| Used for | How |
|---|---|
| Understanding the task | It read the files and explained them, with the traps in each document |
| Planning | I wrote a detailed plan. It checked the plan against the assignment and merged in fixes |
| Code and tests | It wrote the backend, frontend and tests, one step at a time |
| Screen design | A separate design agent drew the screens and a clickable example first |
| Checking | It ran the tests, the checker and replay, and took screenshots |

I made the decisions: the model, the scope, the screen behaviour, review actions, duplicates and what to
publish.

### Key prompts I gave

The requests that shaped the result. They are grouped and reworded for clarity, not copied word for word.

| Stage | What I asked for |
|---|---|
| Understanding | Read the task, schema and documents. Explain the traps and ask when something is unclear |
| Design | Show how the catalog drives both the model calls and the screen, and how a catalog change needs no code change |
| Accuracy | List what accuracy depends on. Decide who produces the citations, and what happens when the value and the wording differ |
| Plan review | Check my plan against the assignment, report conflicts and flaws, then merge the fixes |
| Screen design | Before any code, have a separate design agent produce a mockup |
| Screen behaviour | Show only the actions that make sense for each field state, including conflicts and missing values |
| Robustness | Handle duplicates, provider limits, errors and new documents, with tests that survive catalog changes |
| Safety | Add useful logs with no confidential data. Keep keys out of code and commits |
| Quality | Use clear names, a layered package structure and one global error handler |

### The UI design prompt

The screen was designed over several turns. This is that guidance, put together as one prompt.

---

**Role.** You are a senior front-end engineer and product designer for clinical review tools.

**User.** A drug safety reviewer who checks many reports and needs to work fast without missing errors.

**Task.** Design and build a screen where the reviewer checks values that an AI extracted from a medical
report, against the report itself. Use React 19 and TypeScript.

**Most important.** A wrong value is worse than an empty one. The reviewer must be able to check any value
against its source text, find the risky ones quickly, and never lose work.

**How to work.** Show wireframes and the handling of each field state before writing code. State your
assumptions and keep the design tied to the assignment.

**Read these files first**
- `catalog/field_catalog.json`: the fields, their sections, types, options and rules.
- `schema/extraction.schema.json`: the shape of a result.
- `out/D05.json`: an example with a conflict (two different ages) and a calculated date.
- `out/duplicates.json`: an example of two reports about the same case.

**Requirements**

*Catalog*
1. Build sections, field order, labels, controls and options from the catalog.
2. Do not write any field id in the screen's code. A new field must appear without a code change.

*Layout*
3. Show three columns: the document list, the document text, and the fields.
4. Each document card shows its id, title, number of cases, fields to check, flags and review progress.
   The list can be searched.
5. Group fields by catalog section. If a document has several cases, show one tab for each.

*Controls, by field type*
6. `string`: text box. `integer`, `number`: number box. `date`: date control plus the date in words.
7. `coded`: show all options as buttons, or a dropdown if there are more than 7. `coded_multi`: the same,
   allowing several. `string_list`: tags, edited one item per line.
8. Values cannot be changed until the reviewer chooses Edit.

*Status and confidence*
9. Every field shows `High`, `Medium`, `Low`, `Conflict` or `Not stated`, with a symbol and a word, never
   colour alone.
10. High is quiet and never green. Medium is amber, low orange, conflict crimson, not stated grey.
11. A conflict shows each competing quote, marked A and B.
12. Count the fields that need checking, and offer a "Needs check" filter. Do not reorder fields.

*Evidence*
13. Underline quoted text. Selecting a field highlights its quotes and scrolls to the first.
14. Clicking a quote selects its field.
15. Positions count Unicode code points. Show the document as plain text, never as HTML. If a quote does not
    match its position, warn and do not highlight it.

*Review actions*
16. Offer only the buttons that make sense:

| Field | Buttons |
|---|---|
| Has a value | Accept, Reject, Edit |
| Conflict | Choose value, Keep as conflict |
| Not stated | Confirm not stated, Add value |
| Accepted or rejected | Edit instead, Undo |
| Edited | Edit again, Undo |
| Being edited | Save, Cancel |

17. Keep the model's value visible, crossed out, when it was edited or rejected. Never overwrite it.
18. After accepting or rejecting a field that needed checking, move to the next one.
19. Show review progress for each case and document.

*Checks on input*
20. Disable Save when nothing changed or the value is empty, and say why. Saving the model's own value counts
    as Accept.
21. The server rejects a value that breaks the catalog type, pattern, minimum, maximum or options, or a date
    that does not exist. Show its message.
22. With an unsaved edit, do not switch field. Ask before leaving the document or reloading.

*Duplicates*
23. Show the two reports' fields side by side, marked Same, Differs, Only one or Not stated, with counts, the
    reason, a "Differences only" filter, and the evidence in both reports.

*Screen states*
24. Design loading, error with Retry, server unreachable, no documents, not processed, no case, and
    image-only document. "No case" must look intentional and differ from "could not be processed". One
    damaged file must not hide the other documents.

*Style and speed*
25. Light, calm and friendly. One scale for text size, spacing, corners and colours. IBM Plex Sans, and IBM
    Plex Mono for documents. Short motion that respects "reduced motion". Works on narrow screens.
26. Keyboard: `j`/`k` next and previous, `n` next to check, `a` accept, `r` reject, `e` edit, `u` undo,
    `[`/`]` change case, `Esc` cancel.

*Look, code and safety*
27. Keep the screen neat and uncluttered, with a healthcare colour scheme: clinical teal on soft white. Keep
    amber, orange and crimson only for risk, and green only for acceptance.
28. Give classes, functions and components names that say what they are or do.
29. Handle every error: a message with a way to retry for failed requests, and one catch-all so the screen
    is never blank. On the server, one global handler returns a clear status and message and never leaks
    file contents, stack traces or secrets.
30. Never read, change, show, log or store API keys. The screen never receives one; only the pipeline on
    the server uses it, from the environment.

*New situations*
31. A new document shows "Not processed" until the pipeline runs. A new catalog field shows as "Not stated"
    with a note. A removed field disappears.
32. While a decision is being saved, Save cannot be pressed again. If the server refuses it, change nothing
    on screen and show why.

**Done when** `npx tsc --noEmit` and `npm test` pass, and no field id appears in the screen's code.

**Not in scope now:** sign-in and recording who reviewed what (see "Future ideas").
