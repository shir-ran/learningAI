# Session 8 — Specify the vocabulary-game creation flow

## Outcome

Use Spec-Driven Development (SDD) to define the creator request, Java routing,
game JSON, and behavior before changing production code. The detailed feature
contract and acceptance criteria are in [observations.md](observations.md).

## Creator request

The creator provides source language, target language, an exercise title that
sets context, a nonempty word list, a CEFR level, and a game type. The creator
sets `expandExamples` to `false` when the words are the complete set, or to
`true` when the words are examples and AI should add related words up to a
desired total count.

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

## Work through the spec

Review [observations.md](observations.md) and verify that its field rules,
routing table, game schemas, acceptance criteria, storage rules, and tests all
agree. Keep the remaining context-key question visible until resolved.

## Completion checklist

- [ ] The Java request can distinguish complete words from examples.
- [ ] Input validation defines when the desired total is required.
- [ ] Each route has consistent model, lookup, and map-operation counts.
- [ ] All three game JSON types and their validation rules are specified.
- [ ] Generated translations are validated, persisted, and reused as
  specified.
- [ ] Deterministic tests cover every route and failure behavior.
- [ ] The local-map key decision accounts for context-sensitive meanings.
