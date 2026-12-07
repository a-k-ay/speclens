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

The Gemini API decides "location" from the address of the server that calls it, not from the
key or the visitor. Google's list of countries where the Gemini API is available
(aistudio.google.com/docs/available-regions, checked 2026-12-07) did not include Singapore.
The same setup had worked in October, so the list, or how Google locates Render's
addresses, changed in between. No code or configuration in SpecLens had changed.

## Decision

Run the web service in Render's **Frankfurt** region. Germany is on Google's list, and
Frankfurt is the closest supported Render region to India. Render cannot move a service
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
- An external rule can break a working deployment with no code change. The quick
  diagnosis came from the existing logging: the classifier logs Gemini's message on one
  line, and `ApiExceptionHandler` logs the cause. A scheduled check of the live demo would
  catch this sooner; that is not built yet.
- `render.yaml` records the region, so a new deploy from the Blueprint lands in Frankfurt.
