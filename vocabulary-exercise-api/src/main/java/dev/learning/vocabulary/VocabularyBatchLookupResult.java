package dev.learning.vocabulary;

import java.util.List;

public record VocabularyBatchLookupResult(
        List<TranslationRecord> entries,
        List<String> missingTerms) {
    public VocabularyBatchLookupResult {
        entries = List.copyOf(entries);
        missingTerms = List.copyOf(missingTerms);
    }

    public boolean hasMissingTerms() {
        return !missingTerms.isEmpty();
    }
}
