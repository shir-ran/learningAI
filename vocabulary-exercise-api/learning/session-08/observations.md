# Session 8 observations — Vocabulary-game creation spec

This is the feature spec for creating vocabulary games. It defines the
creator request, routing rules, game JSON, validation, and storage behavior.
The exercise title/context is stored with each translation, but is not part of
the map key. Reuse and collision behavior is defined in
[Translation storage and reuse](#7-translation-storage-and-reuse).

## 1. Creator request

### Who is the requester?
The game creator is authoring a vocabulary game.

### Request fields

| Field                   | Meaning                                                                                          | Required when                                                                                                  |
|-------------------------|--------------------------------------------------------------------------------------------------|----------------------------------------------------------------------------------------------------------------|
| `sourceLanguage`        | Language of the translations                                                                     | Always                                                                                                         |
| `targetLanguage`        | Language the learner is meant to learn, in which the word list is written                        | Always                                                                                                         |
| `exerciseTitle`         | Topic/context for selecting words and translations                                               | Always                                                                                                         |
| `words`                 | Creator-supplied words: either the complete set or examples                                      | Complete list: 8–20 words. Examples: at least 3 words and no more than `desiredTotalWordCount`.               |
| `expandExamples`        | `false`: words are the complete set. `true`: words are examples and AI should add related words. | Always                                                                                                         |
| `desiredTotalWordCount` | Total number of words in the completed game; min value is 8 max value is 20                      | Required when `expandExamples` is `true`; must be at least the number of supplied examples. Omit when `false`. |
| `cefrLevel`             | Learner proficiency level                                                                        | Always                                                                                                         |
| `gameType`              | One of `word_scramble`, `matching_cards`, or `vocabulary_quiz`                                   | Always                                                                                                         |

Reject blank required fields, unsupported game types, and duplicate supplied
words after trimming and case normalization. A complete list must contain
between 8 and 20 unique words and is used as supplied. In examples mode, the
creator must supply at least 3 unique examples; the desired total must be
between 8 and 20 and at least the number of examples. The final list must
contain every supplied example and exactly `desiredTotalWordCount` unique
words.

### Relationship to the current Java request
The existing `ExerciseRequest` has `nativeLanguage`, `targetLanguage`,
`cefrLevel`, `targetWord`, and `why`. Map `nativeLanguage` to
`sourceLanguage`, keep `targetLanguage` and `cefrLevel`, rename `targetWord` to
`words`, and use `why` as the starting point for `exerciseTitle`. Add
`expandExamples`, `desiredTotalWordCount`, and `gameType`.

## 2. Goals and non-goals

### Goals
- Accept a complete word list or examples plus a desired total count.
- Use the title/context to guide word expansion, translations, and exercises.
- Reuse translations in the local map.
- Use AI to supply translations missing from the map.
- Save structurally validated AI-generated translations for future requests.
- Return the requested game type as JSON, including quiz wrong answers.
- Return a useful creator-facing failure without exposing raw exceptions.
- Use a game-type-specific prompt and JSON structure.

### Non-goals for this release
- Dictionary API translation fallback.
- Screening for unsuitable learning material, such as slurs.
- Creator-provided custom instructions, wrong-answer comments, or completion
  comments.
- UI design.
- Learner-facing explanations for correct or incorrect answers.
- Other game types, such as fill-in-the-blank or grammar quizzes.

## 3. Routing and generation flow

Word-list mode and local-map translation coverage are separate facts. Java
checks local translations for a creator-supplied complete list before calling
the model. That direct Java map read is **not** a model-requested tool
execution. A tool execution below means the AI requested the lookup tool.

| Creator input and map state                                                          | Flow                                                                                                                                                                                                                              | Model requests | Model-requested tool executions |
|--------------------------------------------------------------------------------------|-----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|---------------:|--------------------------------:|
| Complete list; all translations local; `vocabulary_quiz`                             | Java reads the map in one batch. It sends the request and all translations to the AI. AI returns the quiz JSON and wrong answers.                                                                                                 |              1 |                               0 |
| Complete list; all translations local; `matching_cards` or `word_scramble`           | Java reads the map in one batch and builds the game JSON itself.                                                                                                                                                                  |              0 |                               0 |
| Complete list; one or more translations missing                                      | Java reads all requested words in one batch and identifies hits and misses. AI returns the game JSON, including translations for misses. Java validates the response and saves valid missing translations.                        |              1 |                               0 |
| Examples; all completed-list translations local; `matching_cards` or `word_scramble` | AI completes the word list and requests one batch lookup. Java executes it and uses the returned entries to build the game JSON; it does not send another model request.                                                          |              1 |                         1 batch |
| Examples; all completed-list translations local; `vocabulary_quiz`                   | AI completes the word list and requests one batch lookup. Java returns the map entries. A second AI request creates the quiz JSON and wrong answers.                                                                              |              2 |                         1 batch |
| Examples; one or more completed-list translations missing                            | AI completes the word list and requests one batch lookup. Java returns map hits and identifies misses. A second AI request supplies translations for misses and returns JSON for chosen game type. Java saves valid translations. |              2 |                         1 batch |

The lookup tool accepts a list of terms so the AI can request all lookups in
one tool execution. A batch insert into the local map is a storage operation,
not a tool execution. Direct Java map reads and writes may be measured
separately from model-requested tool executions.

## 4. Game output contract

All game JSON has `game_type`, `subject`, and `items`. `game_type` must be the
exact requested identifier. `subject` is derived from the exercise title.
Each item corresponds to one word in the final list.

### Matching cards (`matching_cards`)

```json
{
  "game_type": "matching_cards",
  "subject": "Vocabulary: [exercise title]",
  "items": [
    { "word": "target-language word", "translation": "source-language translation" }
  ]
}
```

### Word scramble (`word_scramble`)

```json
{
  "game_type": "word_scramble",
  "subject": "Vocabulary: [exercise title]",
  "items": [
    { "correct_answer": "target-language word", "clue": "source-language translation" }
  ]
}
```

### Vocabulary quiz (`vocabulary_quiz`)

```json
{
  "game_type": "vocabulary_quiz",
  "subject": "Vocabulary Quiz: [exercise title]",
  "items": [
    {
      "question": "target-language word",
      "correct_answer": "source-language translation",
      "wrong_answers": ["plausible option 1", "plausible option 2", "plausible option 3"]
    }
  ]
}
```

Only vocabulary quizzes have wrong answers. Each quiz item has exactly three
wrong answers in the source-language. They should be plausible and appropriate to the source
language, context, and level; they must be distinct from each other and from
the correct answer. Java can validate structure and distinctness. The AI
prompt is responsible for semantic plausibility and incorrectness.

## 5. Validation and acceptance criteria

Java validates the creator request before generation:
- required values are nonblank and `words` is nonempty;
- `gameType` is supported;
- supplied words are unique after trimming and case normalization;
- when `expandExamples` is false, `words` contains between 8 and 20 items and
  `desiredTotalWordCount` is omitted;
- when `expandExamples` is true, `words` contains at least 3 examples,
  `desiredTotalWordCount` is present and between 8 and 20, and the desired
  total is at least the number of supplied examples.

Java validates generated game JSON before returning it:
- valid JSON with the required fields and structure for the requested type;
- `game_type` matches the request;
- `subject` follows the specified title format;
- item count equals the supplied-list size in complete mode or the desired
  total in examples mode; it is between 8 and 20 in either mode;
- every supplied word occurs in the final list exactly once;
- expanded words are unique;
- each word appears in the type-specific field (`word`, `correct_answer`, or
  `question`) and has its translation in the corresponding field;
- each quiz item has exactly three distinct wrong answers in source language, none equal to its
  correct answer after trimming and case normalization.

### Complete list; all translations local; matching cards or word scramble

**Given** a valid complete-list request whose words all have local entries  
**When** the requested type is matching cards or word scramble  
**Then** Java reads the translations in one batch, makes no model request and
no model-requested tool execution, and returns the matching game JSON.

### Complete list; all translations local; vocabulary quiz

**Given** a valid complete-list request whose words all have local entries  
**When** the requested type is vocabulary quiz  
**Then** Java reads the translations in one batch, makes one model request,
and returns quiz JSON with three valid wrong answers per item.

### Complete list; one or more translations missing

**Given** a valid complete-list request with at least one local-map miss  
**When** Java has checked the words in one batch  
**Then** it makes one model request with the context, known translations, and
missing words; the AI returns the game JSON and translations for the misses;
Java validates the game and translations, returns the game, and saves valid
translations in a separate batch storage operation.

### Examples; non-quiz game; all translations local after expansion

**Given** a valid examples-mode request and a desired total count  
**When** the AI expands the list and requests one batch lookup, and every
expanded word has a local translation  
**Then** Java uses the returned map entries to build the game JSON itself,
with one model request and one model-requested tool execution total. It does
not send a follow-up model request on this route.

### Examples; vocabulary quiz; all translations local after expansion

**Given** a valid examples-mode request and a desired total count  
**When** the AI expands the list and requests one batch lookup, and every
expanded word has a local translation  
**Then** Java makes two model requests and one model-requested tool execution;
the second model response contains quiz JSON with three valid wrong answers
per item.

### Examples; one or more translations missing after expansion

**Given** a valid examples-mode request and a desired total count  
**When** the AI expands the list and requests one batch lookup that returns
both hits and misses  
**Then** Java makes two model requests and one model-requested tool execution;
the second model response supplies translations for misses and, for quizzes,
the full quiz JSON. Java builds matching-card or word-scramble JSON after
validating returned translations. Valid missing translations are saved in a
separate batch storage operation.

### Failure

**Given** an invalid request, lookup failure, AI failure, invalid game JSON,
or failed validation  
**When** game creation cannot continue  
**Then** Java records a failure event and returns a friendly creator-facing
message without exposing the raw exception. If saving translations fails
after the game is valid, Java still returns the game and records that the
translations were not saved.

## 6. Model and tool limits

- Maximum model requests per run: 2.
- Maximum model-requested tool executions per run: 1.
- Direct Java map reads and writes do not count as model-requested tool
  executions.
- Calls made by helper classes count as model requests too; no hidden model
  call may bypass the run counter.

## 7. Translation storage and reuse

### Stored record and key
The map key is the normalized target word + source language + target language
+ CEFR level. Each key can have multiple associated translation values. Each
value stores the target word, its source-language translation, the source and
target languages, CEFR level, and the exercise title/context used to generate
it. Exercise title/context is metadata in the value, not part of the key.

### Lookup and collision behavior
- If a value under the key has a title/context equal to the current request,
  reuse that value's translation without further translation logic.
- If no value has a matching title/context and there is exactly one value for
  the key, reuse that translation.
- If no value has a matching title/context and there are multiple values for
  the key, treat the lookup as a miss. Generate a context-specific translation
  and append it under the same key; do not replace the existing values.
- A matching-context value is reused, so normal requests do not create a
  duplicate value for the same key and context.

### Acceptance and save timing
There is no creator confirmation in this release. Java saves every
AI-generated translation only after validating the returned game JSON and
translation fields. For matching cards, extract `word` → `translation`; for
word scramble, extract `correct_answer` → `clue`; for vocabulary quiz, extract
`question` → `correct_answer`.

### Persistence
Keep an in-memory map for fast access and persist entries to local files every
six hours so they survive an application restart. Inserts update memory and
wait for the next scheduled flush; they do not write the file immediately. The
file format and exact persistence mechanism are implementation details to
choose during implementation.

### Save failure
If saving a new translation fails, return the already valid game and record
that the translation was not persisted. A future request may need to generate
the translation again.

## 8. Deterministic testing plan

Use fake model responses and a local/fake map; tests must not call a live AI
service.

- Complete list, all map hits, matching cards or word scramble: one batch map
  read, zero model requests, zero model-requested tool executions.
- Complete list, all map hits, vocabulary quiz: one batch map read, one model
  request, zero model-requested tool executions.
- Complete list with map misses: one batch preflight map read, one model
  request, zero model-requested tool executions; validate and save generated
  translations.
- Examples mode with all hits: one model-requested batch lookup; assert one
  model request for non-quiz types and two for quizzes.
- Examples mode with misses: one model-requested batch lookup and two model
  requests; validate generated translations and the type-specific game.
- Expanded lists retain every example, contain exactly the desired number of
  unique words, and meet the agreed relevance requirement.
- Quiz results have three distinct wrong answers per item, none matching the
  correct answer after normalization.
- A later request reuses a saved translation without requesting it from AI.
- A saved translation record includes its exercise title/context, while the
  lookup key excludes that context.
- Inserts do not persist immediately; the scheduled persistence task writes
  the map every six hours.
- An exact context match is reused; a lone nonmatching value is reused; when
  multiple nonmatching values exist, lookup reports a miss and adding the new
  context-specific value preserves the existing values.
- Invalid requests and AI, lookup, validation, and persistence failures
  follow their acceptance criteria.
- Complete-list requests with 7 or 21 words are rejected; requests with 8 or
  20 words pass the count validation. Examples-mode bounds are also enforced.
- No route exceeds two model requests or one model-requested tool execution.

## 9. Success measures and operational feedback

Track the number of games created, AI model requests, model-requested lookup
tool executions, translations saved and reused, and failures. Track Java
preflight map reads separately from model-requested tool executions if that
activity is useful for operations. In a later version, track manual edits to
created games and use them to assess translation quality.

## 10. Context decision

The context is stored with each translation but excluded from the key. A key
may therefore point to multiple context-tagged values. An exact context match
is preferred. When there is no match, reuse the value only if the key has one
value; if it has multiple values, treat it as a miss and append a new value
without replacing the existing ones. This supports context-sensitive words
such as “bank” while preserving the requested key structure.
