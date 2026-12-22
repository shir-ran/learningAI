package dev.learning.vocabulary;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertFalse;

class ExerciseRequestValidatorTest {
    @Test
    void completeListsMustContainBetweenEightAndTwentyWords() {
        assertTrue(ExerciseRequestValidator.validate(completeRequest(words(7))).stream()
                .anyMatch(error -> error.contains("between 8 and 20")));
        assertTrue(ExerciseRequestValidator.validate(completeRequest(words(21))).stream()
                .anyMatch(error -> error.contains("between 8 and 20")));
        assertTrue(ExerciseRequestValidator.validate(completeRequest(words(8))).isEmpty());
        assertTrue(ExerciseRequestValidator.validate(completeRequest(words(20))).isEmpty());
    }

    @Test
    void exampleModeRequiresThreeExamplesAndTotalBetweenEightAndTwenty() {
        var tooFewExamples = exampleRequest(List.of("one", "two"), 8);
        var tooSmallTotal = exampleRequest(words(3), 7);
        var tooLargeTotal = exampleRequest(words(3), 21);
        var countBelowSeedSize = exampleRequest(words(10), 9);

        assertFalse(ExerciseRequestValidator.validate(tooFewExamples).isEmpty());
        assertFalse(ExerciseRequestValidator.validate(tooSmallTotal).isEmpty());
        assertFalse(ExerciseRequestValidator.validate(tooLargeTotal).isEmpty());
        assertFalse(ExerciseRequestValidator.validate(countBelowSeedSize).isEmpty());
        assertTrue(ExerciseRequestValidator.validate(exampleRequest(words(3), 8)).isEmpty());
        assertTrue(ExerciseRequestValidator.validate(exampleRequest(words(3), 20)).isEmpty());
    }

    @Test
    void rejectsDuplicateWordsAfterTrimAndCaseNormalization() {
        var request = completeRequest(List.of(
                "word1", "WORD1 ", "word2", "word3", "word4", "word5", "word6", "word7"));

        assertTrue(ExerciseRequestValidator.validate(request).stream()
                .anyMatch(error -> error.contains("unique")));
    }

    @Test
    void rejectsDesiredTotalWhenExpandExamplesIsFalse() {
        var request = new ExerciseRequest("Hebrew", "English", "Travel", words(8),
                false, 10, "B1", GameType.MATCHING_CARDS);

        assertTrue(ExerciseRequestValidator.validate(request).stream()
                .anyMatch(error -> error.contains("desiredTotalWordCount must be omitted")));
    }

    @Test
    void rejectsNullAndBlankRequiredFields() {
        var missingSource = new ExerciseRequest(null, "English", "Travel", words(8),
                false, null, "B1", GameType.MATCHING_CARDS);
        var blankTitle = new ExerciseRequest("Hebrew", "English", "  ", words(8),
                false, null, "B1", GameType.MATCHING_CARDS);
        var missingGameType = new ExerciseRequest("Hebrew", "English", "Travel", words(8),
                false, null, "B1", null);

        assertFalse(ExerciseRequestValidator.validate(missingSource).isEmpty());
        assertFalse(ExerciseRequestValidator.validate(blankTitle).isEmpty());
        assertFalse(ExerciseRequestValidator.validate(missingGameType).isEmpty());
    }

    @Test
    void rejectsNullWordList() {
        var request = new ExerciseRequest("Hebrew", "English", "Travel", null,
                false, null, "B1", GameType.MATCHING_CARDS);

        assertTrue(ExerciseRequestValidator.validate(request).stream()
                .anyMatch(error -> error.contains("word list is required")));
    }

    @Test
    void rejectsBlankWordInList() {
        var withBlank = new java.util.ArrayList<>(words(7));
        withBlank.add("   ");
        var request = new ExerciseRequest("Hebrew", "English", "Travel", withBlank,
                false, null, "B1", GameType.MATCHING_CARDS);

        assertTrue(ExerciseRequestValidator.validate(request).stream()
                .anyMatch(error -> error.contains("blank")));
    }

    private static ExerciseRequest completeRequest(List<String> words) {
        return new ExerciseRequest("Hebrew", "English", "Travel", words,
                false, null, "B1", GameType.MATCHING_CARDS);
    }

    private static ExerciseRequest exampleRequest(List<String> words, int desiredCount) {
        return new ExerciseRequest("Hebrew", "English", "Travel", words,
                true, desiredCount, "B1", GameType.MATCHING_CARDS);
    }

    private static List<String> words(int count) {
        return java.util.stream.IntStream.rangeClosed(1, count)
                .mapToObj(index -> "word" + index)
                .toList();
    }
}
