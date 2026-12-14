# Case intake platform

Extracts structured cases from adverse-reaction reports with a language model, and lets a reviewer
check every value against the quote it came from.

## Status

| Part | State |
|---|---|
| Catalog loading, value validation, quote positions | Done, tested |
| Extraction pipeline, OpenAI and Gemini clients, record and replay, `replay.sh` | Built, tested and run |
| REST API, review UI, `start.sh` | Built, tested |
| `out/`, `fixtures/` | Produced for the eight core and four stretch documents |
| Stretch: accept, reject and edit, with progress | Built, tested |
| Stretch: documents S01-S04, duplicate detection and comparison view | Built, tested |
| Stretch: click a quote to select its field, keyboard review | Built, tested |

## Layout

| Path | Contents |
|---|---|
| `backend/` | Java 21, Spring Boot 3 |
| `frontend/` | React 19, TypeScript |
| `documents/`, `catalog/`, `schema/`, `answers/` | Input files, unchanged |
| `out/` | Extraction results and `duplicates.json` |
| `fixtures/` | Recorded model requests and responses |

`pom.xml` and `mvnw` sit at the root so that `./mvnw test` runs from here.

### Backend layers (`backend/src/main/java/com/caseintake/`)

| Folder | What lives there |
|---|---|
| `controller/` | Web addresses (the REST API) |
| `service/` | Business logic; `service/extraction/` is the pipeline |
| `repository/` | Reading and writing files: catalog, documents, fixtures, reviews, outputs |
| `client/` | Calls to the model: OpenAI, Gemini, record and replay |
| `runner/` | The `extract` and `replay` commands |
| `config/` | Settings and wiring |
| `model/` | The data: catalog, document, result, review, model call |
| `dto/` | Shapes sent to the screen and returned by the model |
| `validation/` | Checks on values and quotes |
| `exception/` | Error types and the global exception handler |
| `util/` | Writing JSON, masking secrets in logs |

## Prerequisites

JDK 21, with `JAVA_HOME` pointing at it. Maven is downloaded by the wrapper.

## Start the app

No key needed. In Git Bash, from this folder:

```sh
./start.sh
```

Then open http://localhost:5173. It serves the committed `out/`. Needs JDK 21 and Node 20.17 or later.

## Review actions

Select a field, then accept, reject or edit it (keys `a`, `r`, `e`; `u` undoes). Only the actions that
suit the field's state are offered. Edits are checked against the
catalog. Decisions are saved in `reviews/`, apart from `out/`, so replay is unaffected. `reviews/` is
not committed.

## Model

The committed `out/` and `fixtures/` were produced with **OpenAI `gpt-6-luna`**. Google Gemini
(`gemini-3.8-flash`) is also supported. OpenAI is the default; `--spring.profiles.active=gemini`
switches. It is configuration only; limits and paths are in `application.properties`.

Temperature and reasoning effort use the provider's defaults. To set them for OpenAI, add `--pipeline.temperature=0
--pipeline.reasoning-effort=none` (temperature is only accepted with reasoning off). Use an empty fixtures folder when
changing them, or saved answers are reused.

## Run the pipeline with a key

Copy `.env.example` to `.env` and fill in the key, or set it in the terminal as below. `.env` is
ignored by Git, so share the project through Git rather than by zipping the folder.

```sh
./mvnw -q package -DskipTests
jar=backend/target/backend-0.1.0-SNAPSHOT.jar

export OPENAI_API_KEY=your-key       # PowerShell: $env:OPENAI_API_KEY = "your-key"
java -jar $jar extract

export LLM_API_KEY=your-key          # for Gemini instead
java -jar $jar extract --spring.profiles.active=gemini
```

Run it from this folder. It writes `out/` and records every exchange under `fixtures/`. A rerun
reuses recordings of identical requests.

## Replay without a key

```sh
./replay.sh                          # or: ./replay.sh path/to/catalog.json
```

On Windows, run it in Git Bash. Dependencies must have been downloaded once.

## Logs

Written to the console and to `logs/case-intake.log` (ignored by Git, rotated). They record which
document and step, timings, sizes, status codes and field ids. They never record document text,
extracted values, patient labels, model answers or keys. For more detail when debugging, add
`--logging.level.com.caseintake=DEBUG`.

## Run the tests

```sh
./mvnw test          # Windows: .\mvnw.cmd test
```

For the UI: `cd frontend && npm ci && npm test && npx tsc --noEmit`.

The first run downloads dependencies. Later runs work offline with `./mvnw -o test`.
