# Session 8 observations — Vocabulary-game creation spec

This is the feature spec for creating vocabulary games. It defines the
creator request, routing rules, game JSON, validation, and storage behavior.
The exercise title/context is still an open decision for translation reuse;
see [Open question](#10-open-question).

## 1. Creator request

### Who is the requester?
The game creator is authoring a vocabulary game.

### Request fields

| Field                   | Meaning                                                                                          | Required when                                                                                                  |
|-------------------------|--------------------------------------------------------------------------------------------------|----------------------------------------------------------------------------------------------------------------|
| `sourceLanguage`        | Language of the translations                                                                     | Always                                                                                                         |
| `targetLanguage`        | Language the learner is meant to learn, in which the word list is written                        | Always                                                                                                         |
| `exerciseTitle`         | Topic/context for selecting words and translations                                               | Always                                                                                                         |
| `words`                 | Creator-supplied words: either the complete set or examples                                      | Always; must contain at least 3 words                                                                          |
| `expandExamples`        | `false`: words are the complete set. `true`: words are examples and AI should add related words. | Always                                                                                                         |
| `desiredTotalWordCount` | Total number of words in the completed game; min value is 8 max value is 20                      | Required when `expandExamples` is `true`; must be at least the number of supplied examples. Omit when `false`. |
| `cefrLevel`             | Learner proficiency level                                                                        | Always                                                                                                         |
| `gameType`              | One of `word_scramble`, `matching_cards`, or `vocabulary_quiz`                                   | Always                                                                                                         |

Reject an empty word list, blank required fields, unsupported game types, and
duplicate supplied words after trimming and case normalization. For a complete
list, use exactly the supplied unique words. For examples mode, the final list
must contain every supplied example and exactly `desiredTotalWordCount`
unique words.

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

| Creator input and map state                                                          | Flow                                                                                                                                                                                                                            | Model requests | Model-requested tool executions |
|--------------------------------------------------------------------------------------|---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|---------------:|--------------------------------:|
| Complete list; all translations local; `vocabulary_quiz`                             | Java reads the map in one batch. It sends the request and all translations to the AI. AI returns the quiz JSON and wrong answers.                                                                                               |              1 |                               0 |
| Complete list; all translations local; `matching_cards` or `word_scramble`           | Java reads the map in one batch and builds the game JSON itself.                                                                                                                                                                |              0 |                               0 |
| Complete list; one or more translations missing                                      | Java reads all requested words in one batch and identifies hits and misses. AI returns the game JSON, including translations for misses. Java validates the response and saves valid missing translations.                      |              1 |                               0 |
| Examples; all completed-list translations local; `matching_cards` or `word_scramble` | AI completes the word list and requests one batch lookup. Java executes it and uses the returned entries to build the game JSON; it does not send another model request.                                                        |              1 |                         1 batch |
| Examples; all completed-list translations local; `vocabulary_quiz`                   | AI completes the word list and requests one batch lookup. Java returns the map entries. A second AI request creates the quiz JSON and wrong answers.                                                                            |              2 |                         1 batch |
| Examples; one or more completed-list translations missing                            | AI completes the word list and requests one batch lookup. Java returns map hits and identifies misses. A second AI request supplies translations for misses and returns quiz JSON for all types. Java saves valid translations. |              2 |                         1 batch |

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
wrong answers. They should be plausible and appropriate to the target
language, context, and level; they must be distinct from each other and from
the correct answer. Java can validate structure and distinctness. The AI
prompt is responsible for semantic plausibility and incorrectness.

## 5. Validation and acceptance criteria

Java validates the creator request before generation:
- required values are nonblank and `words` is nonempty;
- `gameType` is supported;
- supplied words are unique after trimming and case normalization;
- `desiredTotalWordCount` is present and at least the example count when
  `expandExamples` is true, and omitted when it is false.

Java validates generated game JSON before returning it:
- valid JSON with the required fields and structure for the requested type;
- `game_type` matches the request;
- `subject` follows the specified title format;
- item count equals the supplied-list size in complete mode or the desired
  total in examples mode;
- every supplied word occurs in the final list exactly once;
- expanded words are unique;
- each word appears in the type-specific field (`word`, `correct_answer`, or
  `question`) and has its translation in the corresponding field;
- each quiz item has exactly three distinct wrong answers, none equal to its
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
Each entry stores the source word, target translation, source language,
target language, and CEFR level. The lookup key is the normalized source
word + source language + target language + CEFR level; the translation is the
value. Whether exercise title/context must also be part of the key remains an
open question because context can change a word's intended meaning.

### Acceptance and save timing
There is no creator confirmation in this release. Java saves every
AI-generated translation only after validating the returned game JSON and
translation fields. For matching cards, extract `word` → `translation`; for
word scramble, extract `correct_answer` → `clue`; for vocabulary quiz, extract
`question` → `correct_answer`.

### Persistence
Keep an in-memory map for fast access and persist entries to local files so
they survive an application restart. The file format and exact persistence
mechanism are implementation details to choose during implementation.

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
- Invalid requests and AI, lookup, validation, and persistence failures
  follow their acceptance criteria.
- No route exceeds two model requests or one model-requested tool execution.

## 9. Success measures and operational feedback

Track the number of games created, AI model requests, model-requested lookup
tool executions, translations saved and reused, and failures. Track Java
preflight map reads separately from model-requested tool executions if that
activity is useful for operations. In a later version, track manual edits to
created games and use them to assess translation quality.

## 10. Open question

Should exercise title/context be part of the local translation key? A word
such as “bank” may need a different translation depending on whether the
exercise is about rivers or finance.
