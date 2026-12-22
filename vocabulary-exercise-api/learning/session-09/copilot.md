## Summary

The spec defines two generation modes:

- **Complete list:** 8–20 unique words; Java first checks translations locally.
- **Examples:** at least 3 supplied examples; AI expands to an exact desired size of 8–20 words.

Routing allows at most two model requests and one model-requested lookup tool per run. Complete non-quiz games with local translations should be built entirely in Java.

## Identified gaps

1. **Examples expansion is not fully validated in `VocabularyGameCreator`.**  
   After the lookup tool result, it never explicitly verifies that:
   - every supplied example remains in `terms`;
   - `terms` is unique;
   - `terms.size()` equals `desiredTotalWordCount`;
   - the count is between 8 and 20.

   `VocabularyGameJsonValidator` also receives only the resulting word list and does not independently enforce the 8–20 or desired-count bounds.

2. **Known translations are not checked against the generated game.**  
   For complete-list quizzes or examples with hits, the validator only checks that a translation is nonblank. It does not verify that target words map to the translations already returned from the local map.

3. **Save failures do not follow the required fallback.**  
   `saveMissingTranslations()` has no catch around `addBatchWithoutReplacing(...)`. A storage exception prevents the otherwise-valid game from being returned, contrary to the spec.

4. **Examples expansion and collision behavior depend on unreviewed classes.**  
   `VocabularyBatchToolCallParser`, `ContextAwareTranslationMap`, and `ExerciseRequestValidator` are not attached. They must guarantee:
   - exactly one batch lookup;
   - exact-context reuse;
   - lone-value reuse;
   - miss and append behavior for multiple values;
   - complete request validation.

5. **Failure handling is only partly visible.**  
   Invalid requests and runtime failures are traced and wrapped, but whether `VocabularyGameCreationException` becomes a friendly creator-facing message cannot be confirmed from these files.

6. **Persistence and operations metrics are outside this implementation.**  
   The creator contains no six-hour scheduled persistence or metrics for games, requests, tool executions, reuse, saves, and failures. Those may exist elsewhere and could not be evaluated.

7. **The timeout unit may be incorrect.**  
   `RunBudget` compares `timeSource.getAsLong()` with `Duration.toNanos()`. If `timeSource` supplies milliseconds, the timeout will effectively be wrong.

## Proposed offline tests

- Complete-list local hits:
  - Matching cards and word scramble: one map batch read, zero model calls/tools.
  - Quiz: one map batch read, one model call, zero tools.

- Complete-list misses:
  - One preflight batch read, one model call, zero tools; validate and save missing translations.

- Examples:
  - All hits, matching/word scramble: one model request and one lookup tool.
  - All hits, quiz: two model requests and one lookup tool.
  - Misses: two model requests and one lookup tool; validate extracted translations and save only misses.

- Expansion validation:
  - Missing examples, duplicate words, 7 or 21 words, and count differing from `desiredTotalWordCount` must fail.
  - 8 and 20 words must pass.
  - Complete mode with 7 or 21 words must fail.

- Validation:
  - Wrong `game_type`, `subject`, item count, duplicate/missing words, and blank fields.
  - Quiz wrong-answer count, blank answers, duplicates, and matches with normalized correct answers.

- Translation reuse:
  - Exact context match, lone nonmatching reuse, and miss with append when multiple contexts exist.
  - Verify key excludes context and stored values include context.
  - Later lookup reuses a saved translation without AI.

- Persistence and failure:
  - Inserts remain in memory without immediate file writes.
  - Fake scheduled task flushes every six hours.
  - Translation save failure returns the valid game and records the failure.

- Limits:
  - Every route remains at or below two model requests and one lookup tool execution.

No files were modified.