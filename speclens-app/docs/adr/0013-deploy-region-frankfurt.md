# ADR 0013: Run the app in Render's Frankfurt region

- **Status:** Accepted (replaces the Singapore region chosen at first deploy)
- **Date:** 2026-12-07

## Context

The live demo was first deployed in Render's Singapore region, the closest one to India, next
to the Neon database (also Singapore). On 2026-12-07 every question on the live site failed
with "Embedding service failed; please try again". The Render log showed the real cause on
every Gemini call, chat and embeddings alike:

```
com.google.genai.errors.ClientException: 400 . User location is not supported for the API use.
```

What we observed:

- Every Gemini call from the Singapore service was rejected with that message, whichever
  question was asked and wherever the visitor was.
- The same setup had worked in October. No code or configuration in SpecLens had changed.
- After the service was recreated in Frankfurt with the same code, key and settings, the
  same calls succeeded.

So the rejection depended on the region the server ran in. **Why** calls from the Singapore
service were rejected is unknown: Google's list of countries where the Gemini API is available
(aistudio.google.com/docs/available-regions, checked 2026-12-07) does include Singapore. We did
not find or test an explanation.

*Correction (2026-12-07):* the first version of this ADR said Google's list did not include
Singapore. That was wrong; the list does include it.

## Decision

Run the web service in Render's **Frankfurt** region: Gemini calls from there work, and it is
the closest Render region to India after Singapore. Render cannot move a service
between regions, so the Singapore service was deleted and a new one created with the same
name, repository, Docker setup and environment variables; the URL
`speclens.onrender.com` was kept.

The Neon database stays in Singapore for now.

## Consequences

- The live demo answers again; no code changed.
- Every database query now crosses from Frankfurt to Singapore. A traceability question,
  which makes a few queries, two tool calls and two Gemini calls, took about 7 seconds end
  to end. Moving Neon to Frankfurt would remove that extra delay, at the cost of a new
  database and re-embedding the six sample documents (the demo seeder does this on first
  start).
- The cause is unknown, so the same error could appear in Frankfurt one day, or Singapore
  could work again. Going back to Singapore would need a fresh check first, not a guess.
- An external rule can break a working deployment with no code change. The quick
  diagnosis came from the existing logging: the classifier logs Gemini's message on one
  line, and `ApiExceptionHandler` logs the cause. A scheduled check of the live demo would
  catch this sooner; that is not built yet.
- `render.yaml` records the region, so a new deploy from the Blueprint lands in Frankfurt.
