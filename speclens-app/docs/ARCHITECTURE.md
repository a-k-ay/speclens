# How SpecLens works: a visual guide

One idea per section: a small diagram, then a few plain sentences. Read it top to bottom the
first time. Words in **bold** are explained in the glossary at the end.

---

## 1. The big picture

```mermaid
flowchart LR
    U["You, in a browser"] --> A["SpecLens app<br/>(Java, Spring Boot)"]
    A --> DB[("Database<br/>PostgreSQL + pgvector")]
    A --> G["Gemini<br/>(Google's AI model)"]
    A --> T["Project tracker API<br/>(mock Jira)"]
```

- The **app** is one Java program. It serves the chat page and does all the work.
- The **database** stores your documents, cut into small pieces, plus a "meaning fingerprint" for each piece.
- **Gemini** is the AI model. SpecLens calls it to understand questions and to write answers.
- The **tracker API** knows tickets, sprints and test results. In the demo it is a fake Jira that lives inside the same app.

---

## 2. What is inside the app

```mermaid
flowchart TB
    W["Web layer<br/>controllers: receive requests"] --> S["Service layer<br/>services: do the work"]
    S --> R["Repository layer<br/>SQL: read and write data"]
    R --> DB[("Database")]
    S --> AI["AI helpers<br/>Gemini calls"]
    S --> TC["Tracker client<br/>HTTP calls"]
```

Spring Boot apps are usually built in layers, like floors of a building:

| Layer | Job | Examples in SpecLens |
|---|---|---|
| Web (controllers) | Receive a request, return JSON | `AgentController`, `DocumentController` |
| Services | The actual logic | `AgentService`, `AskService`, `IngestionService` |
| Repositories | SQL queries | `DocumentRepository`, `RetrievalRepository` |
| Helpers | Talk to outside systems | `EmbeddingService` (Gemini), `TrackerClient` (tracker API) |

Each layer only talks to the one below it, which keeps the code easy to follow and to test.

---

## 3. Flow 1: uploading a document

```mermaid
flowchart LR
    F["PDF or DOCX"] --> C1["Check it<br/>type, size, pages"]
    C1 --> P["Read text<br/>page by page"]
    P --> CH["Cut into chunks<br/>about 1,000 characters"]
    CH --> E["Embed each chunk<br/>(Gemini)"]
    E --> S[("Save chunks,<br/>page numbers, vectors")]
```

1. **Check:** is it really a PDF or DOCX, and not too long? Cheap checks happen first, so a bad file never costs an AI call.
2. **Read** the text of each page separately, so every piece remembers its page number.
3. **Chunk:** cut each page into pieces of about 1,000 characters, overlapping a little so a sentence cut in half still appears whole somewhere.
4. **Embed:** Gemini turns each chunk into a list of 768 numbers (a **vector**) that captures its meaning.
5. **Save** everything in the database. The original file is kept too, so a citation can show the real page.

Code: `IngestionService`, `TextExtractor`, `Chunker`, `EmbeddingService`.

---

## 4. Flow 2: asking a question (the router)

```mermaid
flowchart TB
    Q["Your question"] --> CL{"What kind of<br/>question is it?"}
    CL -- "about the documents" --> D["Document route"]
    CL -- "about live progress" --> L["Tracker route"]
    CL -- "agreed vs built" --> B["Both routes"]
    CL -- "off-topic" --> X["Polite refusal"]
```

- First, Gemini **classifies** the question into one of four **intents**. This is one quick call.
- Then SpecLens follows a fixed plan for that intent. This pattern is called **classify-then-act**.
- If Gemini isn't confident (below 0.6), SpecLens plays safe and uses the document route.

| You ask | Intent | Route |
|---|---|---|
| "What does the BRD say about invoice timing?" | Document question | Documents |
| "Which tickets are blocked this sprint?" | Live status | Tracker |
| "Is the 48-hour invoice rule from CR-3 built and tested?" | Traceability | Both |
| "What's the weather?" | Out of scope | Refused |

Code: `IntentClassifier`, `AgentService`.

---

## 5. Flow 3: the document route

```mermaid
flowchart TB
    Q["Question"] --> E["Embed the<br/>question"]
    E --> V["Search by meaning<br/>(vectors)"]
    E --> K["Search by keywords<br/>(full-text)"]
    V --> M["Merge the two lists<br/>(RRF), keep top 5"]
    K --> M
    M --> T{"Close<br/>enough?"}
    T -- no --> N["Not found"]
    T -- yes --> G["Gemini writes the answer<br/>citing [S1], [S2]"]
    G --> C{"Cites a<br/>real source?"}
    C -- yes --> A["Answer + citations"]
    C -- no --> N
```

1. **Two searches.** Searching by meaning finds passages that say the same thing in different words. Keyword search finds exact terms like `BR-6.4`.
2. **Merge (RRF).** A passage that ranks well in both lists rises to the top.
3. **Close enough?** If even the best passage is far from the question, SpecLens says "Not found" without asking Gemini at all.
4. **Answer.** Gemini sees only the top 5 passages, numbered S1 to S5, and must cite them.
5. **Check.** An answer that cites nothing real is never shown. This is how SpecLens avoids **hallucination**.

Code: `AskService`, `RetrievalRepository`, `ReciprocalRankFusion`, `GroundedPrompt`.

---

## 6. Flow 4: the tracker route (Gemini picks the tools)

```mermaid
sequenceDiagram
    participant S as SpecLens
    participant G as Gemini
    participant T as Tracker API
    S->>G: Question + list of 4 tools
    G->>S: Please call searchTickets(Blocked, current)
    S->>S: Check the arguments are valid
    S->>T: GET /search?status=Blocked&sprint=Sprint 9
    T->>S: LOG-106, LOG-146
    S->>G: Here is the tool result
    G->>S: "LOG-106 and LOG-146 are blocked"
    S->>S: Check every ticket and status came from the tracker
```

- This is **tool calling**: Gemini can't reach the tracker itself. It *asks* SpecLens to run a tool, and SpecLens does it.
- The tools are **read-only**: they can look things up, never change anything.
- SpecLens checks every argument (for example "is LOG-142 a valid ticket key?") **before** any call. A made-up argument is rejected.
- Finally, if the answer mentions a ticket or status the tracker never returned, the answer is **withheld**.

Code: `TrackerTools`, `TrackerIds`, `TrackerClient`, `TrackerAnswerCheck`.

---

## 7. Flow 5: the "both" route (traceability)

```mermaid
flowchart LR
    Q["Is the 48-hour rule<br/>from CR-3 built and tested?"] --> D["Find the<br/>document passages"]
    D --> R["Work out which requirement<br/>CR-003 and BR-8.1"]
    R --> T["Ask the tracker:<br/>tickets + UAT results"]
    T --> G["Gemini compares<br/>agreed vs built vs tested"]
    G --> A["Answer citing pages<br/>and tickets"]
```

Here SpecLens, not Gemini, decides which tracker calls to make, because the steps are always the same:

1. Find what the **documents** say (the agreed requirement).
2. Find **which requirement** it is: an ID in the question, the requirement a change request changes, or the requirement line that best matches the question.
3. Ask the **tracker** for that requirement's tickets and test results.
4. Gemini writes one answer: what was agreed, what was built, what was tested, and any mismatch.

That is **requirements traceability**, a core business-analysis idea, done automatically.

Code: `AgentService.traceability`, `RequirementFinder`.

---

## 8. When something goes wrong

| Problem | What happens |
|---|---|
| The tracker is down or slow | Gives up after 2 to 3 seconds, answers from the documents, and says "Live tracker data is unavailable right now." |
| Gemini isn't sure what you asked | Uses the document route (the safest one) |
| Gemini invents a ticket or status | The answer is withheld; nothing made up is shown |
| The answer isn't in the documents | "Not found in the uploaded documents." |
| Too many questions too fast | HTTP 429 "Too many requests", try again in a minute |
| Gemini's free quota runs out | HTTP 503 "please try again" |

---

## 9. The database tables

```mermaid
erDiagram
    PROJECT ||--o{ DOCUMENT : has
    DOCUMENT ||--o{ CHUNK : "is cut into"
    DOCUMENT ||--o{ GLOSSARY_TERM : defines
    DOCUMENT ||--o| DOCUMENT_FILE : keeps
```

| Table | What one row is |
|---|---|
| `project` | A workspace, e.g. "Northwind Freight" |
| `document` | One uploaded file: name, type, page count |
| `chunk` | One piece of text, with its page number, its 768-number vector and a keyword index |
| `glossary_term` | An abbreviation defined in the document, e.g. e-POD |
| `document_file` | The original file, so pages can be shown as images |

Tables are created by **Flyway** migrations (`V1` to `V4` in `src/main/resources/db/migration`).
Deleting a project deletes everything under it automatically ("cascade").

---

## 10. How code gets to the live site

```mermaid
flowchart LR
    C["git push"] --> GH["GitHub"]
    GH --> CI["GitHub Actions<br/>runs all tests"]
    GH --> RB["Render<br/>builds the Docker image"]
    RB --> LIVE["Live site"]
    LIVE --> NEON[("Neon<br/>database")]
```

- **GitHub Actions** runs every test on each push. Tests use a fake Gemini, so they cost nothing and need no key.
- **Render** builds a **Docker** image from the `Dockerfile` and runs it. It sleeps after 15 idle minutes on the free plan.
- **Neon** hosts the PostgreSQL database in the cloud.

---

## Glossary

| Word | Plain meaning |
|---|---|
| **RAG** | Retrieval-augmented generation: find the relevant text first, then let the AI answer using only that text |
| **Embedding / vector** | A list of numbers that captures what a text means; similar meanings give similar numbers |
| **Chunk** | A small piece of a document, so search can point at the exact page |
| **Cosine similarity** | A score from 0 to 1 for how close two vectors are; SpecLens refuses below 0.58 |
| **pgvector** | A PostgreSQL add-on that stores vectors and finds the nearest ones fast |
| **Full-text search** | Classic keyword search built into PostgreSQL |
| **RRF** | Reciprocal Rank Fusion: a simple way to merge two ranked lists |
| **Hallucination** | When an AI states something that isn't true or isn't in its sources |
| **Intent** | What a question is really asking for, which decides the route |
| **Classify-then-act** | First decide the intent, then follow a fixed plan for it |
| **Tool calling** | The AI asks the app to run a function (like "get ticket LOG-142") and uses the result |
| **Read-only** | Can look things up but can never change anything |
| **Traceability** | Linking a requirement to the work that built it and the tests that checked it |
| **Flyway** | A tool that creates and updates database tables from numbered SQL files |
| **Docker** | Packages the app and everything it needs into one image that runs the same anywhere |
| **CI** | Continuous integration: tests run automatically on every push |

Want more detail on any decision? Each one has a short write-up in [docs/adr](adr/README.md).
