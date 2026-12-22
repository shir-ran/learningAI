I now have a thorough picture of both the spec and the implementation. Here is my analysis.

---

## Gap analysis

### What is fully implemented and tested

| Area | Status |
|---|---|
| `ExerciseRequest` record with field mapping | ✅ |
| `ExerciseRequestValidator` — all branch rules | ✅ |
| `ContextAwareTranslationMap` — lookup, add, collision rules, six-hour persistence, batch insert | ✅ |
| `VocabularyGameJsonValidator` — structure, game_type, subject, item count, word presence, wrong-answer validation | ✅ (mostly) |
| `VocabularyGameCreator` — all six routing branches, budget enforcement, friendly error message | ✅ |
| `VocabularyGamePromptBuilder` — prompt content checks | ✅ |
| `VocabularyGameJsonFactory` — zero-model game assembly | ✅ |
| `AgentRunPolicy`, `TranslationKey`, `TranslationRecord` | ✅ |

---

### Gaps between spec and implementation

#### G1 — `VocabularyGameCreatorTest`: "reuse after save" only tests one round-trip for the complete-list+miss case; examples-mode miss does not have the same reuse assertion

Spec §8: *"A later request reuses a saved translation without requesting it from AI."* The existing test verifies this only for the complete-list path. The examples-mode-with-miss test saves the translation, but no second `create` call checks that the second request hits the map instead of the model.

#### G2 — `VocabularyGameJsonValidatorTest` is nearly empty

The test file contains only two trivial `missing items array` checks. The spec lists a full table of validation rules (§5), and many are tested indirectly through `VocabularyGameCreatorTest`, but `VocabularyGameJsonValidator` itself has no direct unit tests for:
- `game_type` mismatch
- `subject` mismatch (quiz prefix vs non-quiz prefix)
- item count mismatch (too few, too many)
- a word appearing in the wrong field (e.g., translation in the word field)
- a word not in the expected list
- a word appearing twice
- wrong answers: exactly 3 required, non-blank, distinct from each other, distinct from correct answer
- `extractTranslations` correctness for each game type

#### G3 — `ExerciseRequestValidator`: no test for `desiredTotalWordCount` present when `expandExamples` is false

Spec §5: *"when `expandExamples` is false, `desiredTotalWordCount` is omitted."* The implementation rejects it (`errors.add("desiredTotalWordCount must be omitted…")`), but the test file has no assertion covering that rule.

#### G4 — `ExerciseRequestValidator`: no test for blank/null required fields

The validator calls `requireText` for `sourceLanguage`, `targetLanguage`, `exerciseTitle`, and `cefrLevel`, and checks `gameType != null`. None of these paths have direct test coverage.

#### G5 — `ExerciseRequestValidator`: no test for `words` being null

The validator returns early with `"word list is required."` when `words == null`. No test covers this.

#### G6 — `ExerciseRequestValidator`: no test for a blank element inside `words`

The validator checks `words.stream().anyMatch(word -> word == null || word.isBlank())`. No test covers this.

#### G7 — `VocabularyGameCreator`: no test that a save failure after a valid game still returns the game

Spec §6 (Failure) and §7 (Save failure): *"If saving translations fails after the game is valid, Java still returns the game and records that the translations were not saved."* The implementation does not catch save failures; a `RuntimeException` from `addBatchWithoutReplacing` would propagate and be wrapped into a `VocabularyGameCreationException`, causing the caller to lose the already-valid game. This is both an **implementation gap** (the save call is not guarded) and a **missing test**.

#### G8 — `VocabularyGameCreator`: no test that the budget correctly counts model requests across helper classes

Spec §6: *"Calls made by helper classes count as model requests too; no hidden model call may bypass the run counter."* There is a test for the one-request policy failing before the second call, but no test that explicitly verifies the counter is incremented even when the first call comes from inside `createFromExamples` versus `createFromCompleteList`.

#### G9 — `VocabularyGamePromptBuilder`: `buildCompleteListPrompt` and `buildQuizFromKnownTranslations` have no tests

Only `buildExampleExpansionPrompt` is tested. The other two prompt builders are exercised only through the creator integration tests.

#### G10 — `ContextAwareTranslationMap`: no test for `lookupBatch` ordering (hits and misses interleaved)

The spec says Java reads all words in one batch and separates hits from misses. The batch test only checks that inserted records appear after a flush. No test passes a mixed list and verifies that `missingTerms` contains exactly the right words and `entries` contains the right records in the right order.

---

## Proposed test plan

All tests use fakes; no live AI or file-system calls beyond what JUnit's `@TempDir` provides.

### TestFile: `ExerciseRequestValidatorTest` (extend existing)

| Test name | Spec rule |
|---|---|
| `rejectsNullAndBlankRequiredFields` | §5 required fields |
| `rejectsNullWordList` | §5 words nonempty |
| `rejectsBlankWordInList` | §5 words nonempty |
| `rejectsDesiredTotalWhenExpandExamplesIsFalse` | §5 complete-list rules |

### TestFile: `VocabularyGameJsonValidatorTest` (replace/extend existing)

| Test name | Spec rule |
|---|---|
| `rejectsGameTypeMismatch` | §5 game JSON validation |
| `rejectsWrongSubjectPrefix_nonQuiz` | §4, §5 subject format |
| `rejectsWrongSubjectPrefix_quiz` | §4, §5 subject format |
| `rejectsItemCountTooFew` | §5 item count |
| `rejectsItemCountTooMany` | §5 item count |
| `rejectsWordNotInExpectedList` | §5 expanded words unique / every supplied word present |
| `rejectsDuplicateWordInItems` | §5 each word exactly once |
| `rejectsWrongAnswersWithDuplicates` | §5 quiz wrong answers |
| `rejectsWrongAnswerMatchingCorrectAnswer` | §5 quiz wrong answers |
| `rejectsWrongAnswerCountNot3` | §5 quiz wrong answers |
| `rejectsBlankWrongAnswer` | §5 quiz wrong answers |
| `extractTranslationsMatchingCards` | §7 save timing field extraction |
| `extractTranslationsWordScramble` | §7 save timing field extraction |
| `extractTranslationsVocabularyQuiz` | §7 save timing field extraction |

### TestFile: `VocabularyGameCreatorTest` (extend existing)

| Test name | Spec rule / gap |
|---|---|
| `exampleModeWithMissingTranslationsReusesSavedTranslationOnNextRequest` | G1, §8 reuse |
| `saveFailureAfterValidGameStillReturnsGame` | G7, §7 save failure |

### TestFile: `VocabularyGamePromptBuilderTest` (extend existing)

| Test name | Spec rule / gap |
|---|---|
| `completeListPromptIncludesKnownTranslationsAndMissingTerms` | G9, §3 |
| `quizFromKnownTranslationsPromptIncludesAllWordTranslationPairs` | G9, §3 |

### TestFile: `ContextAwareTranslationMapTest` (extend existing)

| Test name | Spec rule / gap |
|---|---|
| `batchLookupSeparatesHitsAndMissesCorrectly` | G10, §3 |

---

## Implementation fix required (G7)

`VocabularyGameCreator.saveMissingTranslations` must catch the exception from `translations.addBatchWithoutReplacing`, log it, and return normally so the already-validated game is not lost. The fix is a one-method change before writing the new test.

---

That is the full plan. Let me know whether to proceed.