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
- **A calculated date is never `high`.** Code checks that the date is written in the quoted text,
  instead of trusting the model to say it worked the date out.
- **A number not written in its quote is never `high`**, for the same reason: it was converted or
  worked out.
- **Every file in `out/` is tested** by `mvnw test`: schema, quotes at their positions, and the
  confidence rules. This proves results are grounded, not that values are right.
- **An uncertain quote position lowers confidence.** If the text repeats and the context does not settle
  which place is meant, the field is at most `medium` and carries a note.
- **Dates must exist on the calendar**, which is stricter than the supplied checker.
- **One rule is named in code:** the option `none` cannot be combined with others, because the
  catalog has no validation key for it.

## Pipeline design

- **Two steps:** triage lists the patients and which of the four case elements each has; code decides
  what is a case. Then one extraction request per case.
- **Whole documents, no chunking:** the longest is about 12,700 characters.
- **Recordings are filed by document, step, case and attempt**, never by prompt or catalog, so replay
  works after a catalog change. A changed document is refused.
- **Retries:** transient errors back off and honour the server's delay; a used-up daily quota, or a
  requested wait of more than two minutes, stops the run and lists the documents still waiting. An unreadable answer is asked for once more, as is a quote that is not in the document.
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

## Triage can flip

One yes or no in the first step decides whether a case exists. In testing with six made-up reports, the
same model said once that a nurse's form had a reporter and once that it had none. The second answer
dropped the whole case. The next improvement is to define "reporter" in the triage prompt, or to ask
again before dropping a case, and to measure it over several runs.

## Future scope

**Model calls today:** a 180 s timeout per request, up to 5 tries for rate limits, server errors and
network failures, waits that start at 5 s and double (or the delay the service asks for), an immediate
stop when the quota is used up, and no second call for a request already recorded. The values are
settings in `application.properties`.

**Not built yet**
- **Better prompt caching.** OpenAI already caches the start of each request automatically: in one
  measured run of `gpt-6-luna`, all 15 extraction calls had 2,230 input tokens cached, 53% of their
  input. The patient is named before the field instructions, which ends the shared start there.
  Moving the name after them might cache about 1,100 tokens more, worth roughly 7% of the cost of an
  extraction call (an estimate) and no noticeable speed. It needs a new run of every document.
- **Lower reasoning effort.** Output is most of the cost and time, and about a third of it is model
  reasoning. It can change answers, so it needs several compared runs first.
- **Jitter on backoff**, so that parallel runs do not all retry at the same moment.
- **A time budget per document**, so that repeated retries cannot hold up a run for long.
- **A circuit breaker and a fallback provider** when one service is down, with the model recorded per
  result so that a mixed run is visible.
- **Token and cost totals per run** in the logs.

## AI tools used

**Claude Code** (Anthropic), used from the terminal and the VS Code extension.

| Used for | How |
|---|---|
| Understanding the task | It read the brief, schema, checker and documents, and explained them back with the traps in each document |
| Planning | I wrote a detailed implementation plan; it cross-checked the plan against the brief and merged the fixes into one |
| Code and tests | It wrote the backend, the frontend and the tests, one milestone at a time |
| UI design | A separate design agent produced wireframes and tokens, then a clickable HTML mockup, before any React |
| Checking | It ran the tests, the checker and replay, and took screenshots of the screen |

I set the direction and made the choices: provider and model, scope, building in steps, one quote per
list field, adding review actions and duplicates, which UI behaviour to change, and what to publish.

### Key prompts I gave

Only the prompts that shaped the result, in order, with spelling tidied.

**Understanding and planning**
- "Please understand the code folder structure, task and schema. Explain to me what you understand, and ask if you have any question."
- "Explain how we are going to use the catalog for the UI and the LLM call, and who provides the citations, the service or the AI. What folder structure is easy to maintain? Refer to the scoring section. We also need the case where the catalog is updated: it should work without any code change."
- "What are the moving parts of this pipeline? On which factors does the accuracy depend? Can we use a model that provides the citations? Please check carefully."
- "Java searches for the value in the document, but suppose the field value is decided by the LLM and the wording is different?"
- "I have prepared this plan. Cross-check it carefully and tell me any conflicts or flaws." Then: "Merge properly. The main reference is my plan; where there is a conflict, take what suits best."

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

### Later prompts

**UI design**
- "Before code, spin up another agent to create a mockup for the UI."
- "We need to improve the look and feel of the UI to be more user friendly, but according to the requirement."
- "If we click Edit then Accept and Reject are not needed. Handle the UI use cases properly based on the possibilities."

**Building and reviewing**
- "Create a submission folder, keep backend and frontend separate, and put everything they asked for in it."
- "Is there anything in the requirement about editing a conflicting or any other field from the UI? Please implement that too. You created separate folders for the LLM providers; use one folder with proper file names."
- "Have we considered the duplicate scenario?"
- "Make these test cases generic so they don't fail when the catalog changes. Why must the API key be added again if it is already in `.env`?"
- "Add proper logs so we can debug, but make sure no confidential data is logged."
- "We only push to GitHub what we are asked, nothing extra."

### The UI design prompt

The screen was designed over several turns, not from one message. This is that guidance gathered into one
prompt: the UI part of my first prompt, my later corrections, and the checks agreed while building. The
brief sent to the design agent at the start is at the end.

#### Goal
Design a review screen for a safety reviewer who checks values that an AI extracted from a medical
report. A wrong value is worse than an empty one. The reviewer must be able to check every value against
the text it came from, and find the risky ones quickly. It must be friendly to use, not a generic admin
dashboard. Use React 19 and TypeScript.

#### Reference files
| File | Use it for |
|---|---|
| `catalog/field_catalog.json` | Sections, field order, labels, types, options, rules |
| `schema/extraction.schema.json` | The shape of the results |
| `out/D05.json` | A real result with a conflict and a calculated date |
| `out/duplicates.json` | The duplicate groups |

A catalog field:
```json
{"id": "patient_age_years", "label": "Age (years)", "section": "patient",
 "type": "integer", "validation": {"min": 0, "max": 120}, "guidance": "..."}
```
Three results from `out/D05.json`:
```json
{"status": "extracted", "value": "male", "confidence": "high",
 "provenance": [{"quote": "Sex: Male", "start": 289, "end": 298}]}

{"status": "conflict",
 "provenance": [{"quote": "Age: 54", "start": 281, "end": 288},
                {"quote": "45-year-old gentleman", "start": 756, "end": 777}],
 "note": "Conflicting ages stated: 54 and 45."}

{"status": "extracted", "value": "2026-04-04", "confidence": "medium",
 "provenance": [{"quote": "... for two days.", "start": 1162, "end": 1244}],
 "note": "Calculated as two days before the 6 April 2026 visit. ..."}
```
A duplicate group:
```json
{"groups": [{"document_ids": ["S01", "S02"], "confidence": "high", "reason": "..."}]}
```

#### Rules that always apply
1. Take sections, order, labels, controls and options from the catalog. Never write a field id in the UI
   code. A new field must appear without a code change.
2. Positions count Unicode code points. Show document text as plain text, never as HTML.
3. Never show status or confidence by colour alone. Always add a symbol and a word.

#### Layout
- **Header:** product name, number of documents, number of fields still to check, and a switch between
  Review and Duplicates.
- **Left:** document cards with id, title, number of cases, "to check" count, duplicate tag, flags and
  review progress, with a search box.
- **Middle:** the document shown as a page. Cited text is underlined.
- **Right:** the fields, grouped in one card per catalog section. When there is more than one case, show
  one tab per case. Keep the case name, progress and counts visible while scrolling.

#### Controls by field type
| Type | Control |
|---|---|
| `string` | Text box |
| `integer`, `number` | Numeric text box |
| `date` | Date control, with the date also written out ("4 Apr 2026") |
| `coded` | All options as selectable buttons; a dropdown when there are more than 7 |
| `coded_multi` | Selectable buttons, more than one allowed |
| `string_list` | Tags; when editing, one item per line |

Controls are read-only until the reviewer chooses Edit.

#### Status, confidence and risk
| Case | Show |
|---|---|
| High | Neutral, quiet. Never green |
| Medium | Amber, dotted left bar |
| Low | Orange, solid left bar |
| Conflict | Crimson card with each competing quote, marked A and B in the text too |
| Not stated | Grey, dashed empty control |
| Empty list found in the document | "None, stated in the document" (different from "Not stated") |

Count chips and a "Needs check" filter lead to conflicts, low and medium values. A reviewed field no
longer counts. After Accept or Reject on one of these, move to the next one automatically. Never
reorder fields.

#### Evidence
Selecting a field highlights all its quotes and scrolls to the first. Clicking a highlighted quote
selects its field. If a quote does not match the text at its position, warn and do not highlight it.

#### Review actions: show only what makes sense
| Field state | Buttons |
|---|---|
| Has a value, not reviewed | Accept, Reject, Edit |
| Conflict | Choose value, Keep as conflict |
| Not stated | Confirm not stated, Add value |
| Accepted or rejected | Edit instead, Undo |
| Edited | Edit again, Undo |
| While editing | Save and Cancel only |

An edited or rejected field keeps the model's value visible, crossed out. Model results are never
overwritten.

#### Validation
In the screen:
- Save is disabled when nothing changed or the value is empty (an empty list is allowed for
  `string_list`), and the reason is shown.
- Saving the same value as the model's counts as Accept.
- Save cannot be pressed twice.
- With an unsaved edit, stay on the field and say "Save or cancel your edit first". Ask before leaving
  the document or reloading.

On the server, shown to the user as a message:
- The value must fit the catalog type, pattern, minimum, maximum and option codes; a date must exist.
- The option `none` cannot be combined with others.
- Only a value the model gave can be rejected.

#### Duplicates view
Show the two reports' fields side by side, each marked Same, Differs, Only one or Not stated, with a
count of each, the reason and confidence, and a "Differences only" filter. Selecting a row highlights
its evidence in both documents. Comparison ignores case, spacing and list order. When there are no
duplicates, say so.

#### Screen states
Loading; error with Retry; cannot reach the server; no documents; not processed yet; no case (with the
reason, looking intentional); image-only document that could not be processed (not the same as "no
case"); one damaged result file must not hide the other documents.

#### Style and keyboard
Light, calm and clear. IBM Plex Sans for the interface, IBM Plex Mono for documents. Background
`#f3f5f9`, accent `#1d4ed8`, medium `#7a5200`, low `#a8420b`, conflict `#a50e3c`, highlight `#ffe27a`.
Short transitions; respect reduced motion; usable on narrow screens; visible focus.
Keys: `j`/`k` next and previous field, `n` next to check, `a` accept, `r` reject, `e` edit, `u` undo,
`[`/`]` change case, `Esc` cancel.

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
