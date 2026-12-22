# Session 8 — Specify the vocabulary-game creation flow

## Outcome

Use Spec-Driven Development (SDD) to define the creator request, Java routing,
game JSON, and behavior before changing production code. The detailed feature
contract and acceptance criteria are in [observations.md](observations.md).

## Creator request

The creator provides source language, target language, an exercise title that
sets context, a word list, a CEFR level, and a game type. A complete word list
must contain 8–20 words. An examples list must contain at least 3 words. The creator
sets `expandExamples` to `false` when the words are the complete set, or to
`true` when the words are examples and AI should add related words up to a
desired total count from 8 to 20; that total must be at least as large as the
examples list.

## Flow and limits

- Java checks local translations for a complete creator-supplied list before
  calling AI. That direct map read is separate from a model-requested tool
  execution.
- A complete list with all translations can be turned into matching-card or
  word-scramble JSON by Java. A vocabulary quiz needs one model request for
  distractors.
- For examples, AI completes the list and requests one batch lookup. Java
  returns the local entries. A second model request is needed for a quiz or
  to supply translations missing from the map. Java can build non-quiz JSON
  when all translations are available.
- The run allows at most two model requests and one model-requested tool
  execution. A batch map insert is a storage operation, not a tool execution.
- Translation records are persisted to local files by a scheduled flush every
  six hours; inserting a translation updates memory and does not write the
  file immediately.

## Work through the spec

Review [observations.md](observations.md) and verify that its field rules,
routing table, game schemas, acceptance criteria, storage rules, and tests all
agree. The title/context is stored with each translation but excluded from its
key. Reuse matching context; if there is no match, reuse a lone value or treat
multiple values as a miss and append a new value without replacing existing
ones.

## Completion checklist

- [ ] The Java request can distinguish complete words from examples.
- [ ] Input validation defines when the desired total is required.
- [ ] Each route has consistent model, lookup, and map-operation counts.
- [ ] All three game JSON types and their validation rules are specified.
- [ ] Generated translations are validated, persisted, and reused as
  specified.
- [ ] Deterministic tests cover every route and failure behavior.
- [ ] Translation records include the title/context as metadata, not in the
  key.
- [ ] A context mismatch reuses a lone value, but treats multiple values as a
  miss and preserves them when adding a new one.

## Run the live smoke test

Follow [smoke-test.md](smoke-test.md) to run the application against Gemini and
check the generated game and local translation persistence.

On normal shutdown, pending translations are flushed immediately. The
standalone app also registers a JVM shutdown hook for graceful shutdown; while
it is running, the scheduled flush still runs every six hours.
