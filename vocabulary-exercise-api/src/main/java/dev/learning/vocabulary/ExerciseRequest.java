package dev.learning.vocabulary;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;
import java.util.ArrayList;
import java.util.Collections;

/**
 * Input supplied by a game creator.
 *
 * sourceLanguage is the language used for translations; targetLanguage is
 * the language of the vocabulary being practiced.
 */
public record ExerciseRequest(
        String sourceLanguage,
        String targetLanguage,
        String exerciseTitle,
        List<String> words,
        boolean expandExamples,
        Integer desiredTotalWordCount,
        String cefrLevel,
        GameType gameType) {

    public ExerciseRequest {
        words = words == null
                ? null
                : Collections.unmodifiableList(new ArrayList<>(words));
    }

    @JsonCreator
    public static ExerciseRequest fromJson(
            @JsonProperty("sourceLanguage") String sourceLanguage,
            @JsonProperty("nativeLanguage") String nativeLanguage,
            @JsonProperty("targetLanguage") String targetLanguage,
            @JsonProperty("exerciseTitle") String exerciseTitle,
            @JsonProperty("why") String why,
            @JsonProperty("words") List<String> words,
            @JsonProperty("targetWord") String targetWord,
            @JsonProperty("expandExamples") Boolean expandExamples,
            @JsonProperty("desiredTotalWordCount") Integer desiredTotalWordCount,
            @JsonProperty("cefrLevel") String cefrLevel,
            @JsonProperty("gameType") GameType gameType) {
        List<String> requestedWords = words != null
                ? words
                : targetWord == null ? null : java.util.Collections.singletonList(targetWord);
        return new ExerciseRequest(
                sourceLanguage != null ? sourceLanguage : nativeLanguage,
                targetLanguage,
                exerciseTitle != null ? exerciseTitle : why,
                requestedWords,
                Boolean.TRUE.equals(expandExamples),
                desiredTotalWordCount,
                cefrLevel,
                gameType != null ? gameType : GameType.VOCABULARY_QUIZ);
    }

    /**
     * Compatibility constructor for the original one-word exercise flow.
     * New game-creation callers should use the full request constructor.
     */
    @Deprecated
    public ExerciseRequest(
            String nativeLanguage,
            String targetLanguage,
            String cefrLevel,
            String targetWord,
            String why) {
        this(nativeLanguage, targetLanguage, why, Collections.singletonList(targetWord), false,
                null, cefrLevel, GameType.VOCABULARY_QUIZ);
    }

    /** Compatibility accessor for the original one-word flow. */
    @Deprecated
    public String nativeLanguage() {
        return sourceLanguage;
    }

    /** Compatibility accessor for the original one-word flow. */
    @Deprecated
    public String targetWord() {
        return words == null || words.isEmpty() ? null : words.get(0);
    }

    /** Compatibility accessor for the original one-word flow. */
    @Deprecated
    public String why() {
        return exerciseTitle;
    }
}
