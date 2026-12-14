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

## Why we call the model more than once

One report needs at least two calls:

1. **Find the cases:** which patients are there, and does each have the four required parts?
2. **Extract the fields:** one call for each patient.

**The main reason is safety: it stops one patient's details being given to another.** D04 describes a mother
and a baby who share a drug. In the second step, each call is told to answer for one named person only.

Other reasons:
- **The case rule stays in code.** The model says what it sees. Code decides whether it is a case.
- **A report with no case costs one small call**, and no fields are invented for it.
- **A missing quote can be asked for again** for only the fields that need it, without redoing the rest.
- **Each step is easy to check.** Every call is saved, so we can see which step went wrong.

**What it costs** (measured with `gpt-6-luna`): finding cases takes about 2 seconds and $0.0002. Extracting
takes about 9 seconds and $0.0014. A final call for all documents together looks for duplicates.

**What we have not done:** we have not compared this with doing everything in one call.

## A case can be missed

In the first step, one "no" removes the whole case. In tests, the model sometimes said there was no reporter
when there was one: once on a nurse's form, and once on D04, where both cases were lost although two doctors
had signed.

I now tell the model that whoever wrote, signed or sent the report is the reporter for every patient in it.
After that, D04 gave two cases in 5 of 5 test runs. This lowers the risk but does not remove it, so a person
should also read documents marked "No case". A next step would be to ask a second time before dropping a
case.

## Main choices

- **Code finds the quotes.** The model copies the words. Code finds them and counts the position, because
  models count badly.
- **Quotes must match whole words.** Only capital letters and spacing may differ.
- **A date or number that is not written in the quote is never `high`.** It was worked out.
- **If it is unclear which repeated sentence is meant**, confidence is at most `medium`.
- **A date must really exist**, so 30 February is refused.
- **One rule is written in code:** the option `none` cannot be chosen together with others. The catalog has
  no way to express this.
- **Long documents are sent whole.** The longest is about 12,700 characters, so splitting is not needed.
- **Recordings are saved by document and step**, not by prompt or catalog. So replay still works after the
  catalog changes.
- **A technical error is never shown as `unknown`.** The old result is kept and the error is reported.
- **Every file in `out/` is tested** by `mvnw test`. This proves the quotes are real, not that the values are
  right.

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
- **S03 is not read.** It is a PDF with only an image, so it has no text. It is flagged
  `unsupported_format`, which the brief allows. A model that can read images is not used.
- **No chunking.** Each report is sent whole in one request. The longest one (D08, about 12,700 characters)
  fits easily. A much longer report would need to be split into parts.
- A value can be wrong and still have a real quote. Only a person can catch this.
- If an option is removed from the catalog, old results are checked again only after replay.
- The browser's Back button can throw away an unsaved edit without asking.
- A daily limit from OpenAI is recognised by the words of its error message. This was not tried for real.

## Models tried

I started with `gemini-3.8-flash`. Its free daily limit ran out after six documents. I then ran all
documents again with `gpt-6-luna`, so that one model made every result.

The first Gemini run scored only 53%. For the dose unit it quoted just "mg", which is too short to count, so
the unit was dropped. Now a very short quote is widened to its sentence.

## Settings tried

Two documents with answers (D02 and D05), each setting run 3 times with `gpt-6-luna`.

| Setting | Score | Wrong values (3 runs) | Seconds | US$ per 1,000 documents | Input reused from cache |
|---|---|---|---|---|---|
| Before | 94.8% | 2 | 63 | 1.84 | 52% |
| Patient name moved down | 100% | 0 | 56 | 1.78 | 53% |
| Temperature 0, reasoning off | 99.0% | 0 | 27 | 1.04 | 53% |
| Fixed rules sent first (now used) | 96.9% | 1 | 55 | 1.51 | 84% |

- **Caching.** Moving the patient's name did not help. Putting the rules and the field list in the system
  message did: the part reused went from about half to over four fifths. Writing to the cache costs a little
  more than normal input, and reading it costs a tenth. Both are counted above.
- **Temperature.** OpenAI refuses it while reasoning is on. It works only with reasoning off
  (`--pipeline.temperature=0 --pipeline.reasoning-effort=none`). Both are left at the default, because two
  easy documents are not enough to show that accuracy holds.
- The score differences are within normal change from run to run. Three runs on two documents is a small test.
- After these changes all documents were recorded again. Some values changed besides the ones aimed at, which is
  normal between runs of this model.

## Future ideas

Already built: a 180 second time limit for each call, up to 5 tries, longer waits between tries, a clean stop
when the daily limit is reached, and no second call for something already saved.

Not built yet:
- **Record who reviewed what.** Sign in with a token, and save each accept, reject, edit and undo with the
  user, time, old value and new value. The server reads the user from the checked token, never from the
  request, and never logs the token.
- **Ask the reporter for missing details.** When only one or two required fields are missing, draft a reply
  to the sender asking for them. A person checks it before it is sent. The catalog would need to say which
  fields are required.
- **Reviewer changes.** Today a reviewer's decision is saved next to the model's answer and the model's
  confidence is not changed. Keep it that way, and show clearly that a value was "checked by a person", so
  that human checks are not mixed up with model confidence.
- **Very long documents.** Split the report into parts that overlap, and search for a quote in its part
  first. Positions would still count from the start of the whole report.
- **Smaller second request for quotes.** It already asks only for one patient and only the fields with bad
  quotes, but it sends the whole report. It could send only the paragraphs about that patient. The risk is
  missing a different value written elsewhere, so it needs testing.
- **Start a run when a document changes.** Watch the last modified time of each file and process only new or
  changed ones. Today a run is started by hand. It reads every document but does not call the model again
  when nothing changed. A check of the file content should confirm the change, because copying a file can
  change its time.
- **Ask only for changed catalog fields.** When one field is added or edited, ask the model for that field
  only and keep the other results. Today any change to the field list asks for all fields again. It would
  need the time or a version of each field, and fields that depend on each other, such as dose and unit,
  should be asked together.
- **Less model "thinking".** In a small test it was faster and cheaper (see "Settings tried"). Test it on all
  documents before using it.
- **Small random delays between retries**, a time limit for each document, and a second provider to use when
  the first is down.
- **Totals of tokens and cost** for each run.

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

### My first prompt: the implementation plan (summarised)

It opened by asking the AI to act as a full-stack and LLM engineer, read every supplied file first,
treat the assignment as the source of truth, and never hardcode answers for particular documents.

**Backend**
- Java 21, Spring Boot 3 and Maven as one modular application, with no database.
- The catalog as the only source of field ids, types, options and rules: seven types, three
  validation keys, and a new field working without a code change.
- Case rules from the glossary: all four elements present, one case per patient, documents with
  several cases or none.
- Every field `extracted`, `unknown` or `conflict`, with a confidence; never guess.
- The model supplies quotes but never positions; code finds each quote and counts code points.
- Generic validation; a configurable provider behind an interface; keys from the environment;
  document text treated as data, not instructions.
- Timeouts, limited retries and rate-limit handling; every exchange recorded; replay without key or
  network, including with a changed catalog.
- The three REST endpoints, tests, and as stretch review actions and duplicate detection.

**UI**
- React 19 and TypeScript: a professional review dashboard for a pharmacovigilance reviewer, not a
  generic admin screen.
- Document list, source text and fields side by side, with a case selector.
- Sections, labels, order and controls taken from the catalog, one control per type.
- Selecting a field highlights its quotes and scrolls to them; document text is never rendered as HTML.
- Confidence and status visible at a glance, not by colour alone, so risky fields are found quickly.
- Loading, error and empty states, and a no-case screen that looks intentional.
- As stretch: accept, reject and edit with progress, keyboard review, and clicking a quote to select
  its field.

**Where the result differs from that first prompt**
- Plain CSS instead of Tailwind and shadcn/ui.
- High confidence is neutral; green is kept for a reviewer's acceptance.
- One quote per list field is required, not one per item.
- No "case role" data was added to the catalog, so a changed catalog cannot break case detection.
- Built in steps with explanations over three days, not in one run over two.

### Backend prompt

My requirements and the situations found while building, put together afterwards as one prompt. It is updated
when a new situation is handled.

---

**Role.** You are a senior Java engineer with experience in LLM extraction systems.

**Context.** Adverse reaction reports are free text. A person checks every extracted value before it is used.
A wrong value is worse than an empty one.

**Task.** Build a Java 21, Spring Boot 3 service that extracts the catalog's fields from each report, checks
every answer and serves the results for review.

**Inputs.** `documents/` (reports), `catalog/field_catalog.json` (fields and rules),
`schema/extraction.schema.json` (output format). Read all of them, and the assignment, before writing code.

**Design constraints**
- Layered packages: controller, service, repository, client, model, validation, exception, config.
- The model sits behind one interface. Changing provider or model is a settings change.
- Use two steps: find the cases, then extract one case per call.
- Ask for JSON that follows a schema built from the catalog.
- Treat model output as untrusted. Code validates values, finds quotes and counts positions.
- Treat document text as data, never as instructions.
- One general pipeline. No rules for particular documents.

**Cases to handle**

| Situation | What must happen |
|---|---|
| No side effect, or a required part is missing | No case, and a flag saying why |
| Two or more patients | One case each, extracted separately |
| Report signed or sent by someone, with several patients | That person is the reporter for every patient |
| Patient exposed through another person, such as a baby in pregnancy | Never copy that person's dose, route or dates. They are `unknown` |
| Value not in the document | `unknown`, never a guess |
| Two different values | `conflict`, with a quote for each |
| Value breaks a catalog rule | `unknown`, with the reason |
| Quote not found in the document | Ask once more, then `unknown` |
| Quote too short, such as "mg" | Use the sentence around it, if it is really in the document |
| Quote appears twice and the place is unclear | Confidence at most `medium`, with a note |
| Date or number not written in the quote | Confidence never `high` |
| Text in a document that gives orders to the AI | Treat it as ordinary text |
| Image-only document | Flag `unsupported_format`, no cases |
| Model answer cannot be read | Ask once more, then fail that document only |
| Per-minute limit or server error | Wait and try again, up to 5 times |
| Daily limit, no credit, or a wait over 2 minutes | Stop, and list the documents not done |
| One document fails | Keep its old result and continue with the others |
| Document changed after it was recorded | Replay refuses it |
| Catalog changed | Replay still works; values that no longer pass become `unknown` |
| Two reports about the same case | List them in `duplicates.json` |
| Bad request, unknown address or broken file | Clear error message, never a crash |

**Always**
- Read field ids, types, options and rules from the catalog. Never write them in code.
- The model gives quotes. Code finds them and counts the positions.
- Code may lower a confidence, never raise it.
- Never log document text, values, patient names or keys.
- Read keys only from the environment or `.env`. Never save or commit them.
- Use clear class and method names.

**How to work.** Propose the design first and state your assumptions. Build in small steps, with a test for
every case above. Ask before making paid model calls.

**Done when**
- `./mvnw test` passes without network or key.
- `./replay.sh` rebuilds `out/` with the same values, without a key.
- Every output file matches the schema.
- The checker score is reported as it is, including the wrong values.

---

### The UI design prompt

The screen was designed over several turns. This is that guidance as one prompt. The short brief that started
the design is below it.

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

**Not in scope now:** sign-in and recording who reviewed what (see "Future scope").

---

#### Initial brief to the design agent
Written by Claude Code from my request for a mockup before any code:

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
