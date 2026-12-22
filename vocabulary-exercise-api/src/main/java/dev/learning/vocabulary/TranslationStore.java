package dev.learning.vocabulary;

import java.util.List;

/** Storage operations required by VocabularyGameCreator. */
interface TranslationStore {
    VocabularyBatchLookupResult lookupBatch(ExerciseRequest request, List<String> terms);
    void addBatchWithoutReplacing(List<TranslationRecord> records);
}
