package dev.learning.vocabulary;

import java.util.List;

public record VocabularyBatchLookupArguments(List<String> terms) {
    public VocabularyBatchLookupArguments {
        terms = terms == null ? null : List.copyOf(terms);
    }
}
