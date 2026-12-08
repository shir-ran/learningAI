package dev.learning.vocabulary;

import java.util.Objects;

/** A translated vocabulary term together with the context that produced it. */
public record TranslationRecord(
        String targetWord,
        String sourceTranslation,
        String sourceLanguage,
        String targetLanguage,
        String cefrLevel,
        String exerciseTitle) {

    public TranslationRecord {
        Objects.requireNonNull(targetWord, "targetWord is required");
        Objects.requireNonNull(sourceTranslation, "sourceTranslation is required");
        Objects.requireNonNull(sourceLanguage, "sourceLanguage is required");
        Objects.requireNonNull(targetLanguage, "targetLanguage is required");
        Objects.requireNonNull(cefrLevel, "cefrLevel is required");
        Objects.requireNonNull(exerciseTitle, "exerciseTitle is required");
    }

    public TranslationKey key() {
        return new TranslationKey(targetWord, sourceLanguage, targetLanguage, cefrLevel);
    }
}
