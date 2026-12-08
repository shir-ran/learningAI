package dev.learning.vocabulary;

import java.util.Locale;
import java.util.Objects;

/** Context is deliberately excluded from this key. */
public record TranslationKey(
        String targetWord,
        String sourceLanguage,
        String targetLanguage,
        String cefrLevel) {

    public TranslationKey {
        targetWord = normalize(targetWord, "targetWord");
        sourceLanguage = normalize(sourceLanguage, "sourceLanguage");
        targetLanguage = normalize(targetLanguage, "targetLanguage");
        cefrLevel = normalize(cefrLevel, "cefrLevel");
    }

    private static String normalize(String value, String field) {
        Objects.requireNonNull(value, field + " is required");
        return value.strip().toLowerCase(Locale.ROOT);
    }
}
