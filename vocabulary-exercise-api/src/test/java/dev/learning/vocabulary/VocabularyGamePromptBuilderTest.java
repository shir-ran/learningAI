package dev.learning.vocabulary;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;

class VocabularyGamePromptBuilderTest {
    @Test
    void quizPromptMakesTheJsonEnvelopeAndQuestionMeaningExplicit() {
        var request = new ExerciseRequest(
                "Hebrew", "English", "Travel around a city", List.of("street", "station", "ticket"),
                true, 8, "B1", GameType.VOCABULARY_QUIZ);

        String prompt = new VocabularyGamePromptBuilder().buildExampleExpansionPrompt(request);

        assertTrue(prompt.contains("top-level JSON object must contain exactly these keys: "
                + "\"game_type\", \"subject\", and \"items\""));
        assertTrue(prompt.contains("Never use the game type name (such as \"vocabulary_quiz\") "
                + "as an array key"));
        assertTrue(prompt.contains("question is exactly the target-language vocabulary word itself, "
                + "not a sentence or clue"));
        assertTrue(prompt.contains("\"items\":[{\"question\":\"target-language word\""));
    }

    @Test
    void completeListPromptIncludesKnownTranslationsAndMissingTerms() {
        var request = new ExerciseRequest(
                "Hebrew", "English", "Travel around a city",
                List.of("street", "station", "ticket", "platform",
                        "bridge", "taxi", "metro", "bus"),
                false, null, "B1", GameType.MATCHING_CARDS);
        var known = List.of(
                new TranslationRecord("street", "רחוב", "Hebrew", "English", "B1", "Travel around a city"),
                new TranslationRecord("station", "תחנה", "Hebrew", "English", "B1", "Travel around a city"));
        var result = new VocabularyBatchLookupResult(known, List.of("ticket", "platform"));

        String prompt = new VocabularyGamePromptBuilder().buildCompleteListPrompt(request, result);

        assertTrue(prompt.contains("complete word list"));
        assertTrue(prompt.contains("street"));
        assertTrue(prompt.contains("רחוב"));
        assertTrue(prompt.contains("ticket"));
        assertTrue(prompt.contains("platform"));
    }

    @Test
    void quizFromKnownTranslationsPromptIncludesAllWordTranslationPairs() {
        var request = new ExerciseRequest(
                "Hebrew", "English", "Travel around a city",
                List.of("street", "station", "ticket", "platform",
                        "bridge", "taxi", "metro", "bus"),
                false, null, "B1", GameType.VOCABULARY_QUIZ);
        var translations = List.of(
                new TranslationRecord("street", "רחוב", "Hebrew", "English", "B1", "Travel around a city"),
                new TranslationRecord("station", "תחנה", "Hebrew", "English", "B1", "Travel around a city"));

        String prompt = new VocabularyGamePromptBuilder()
                .buildQuizFromKnownTranslations(request, translations);

        assertTrue(prompt.contains("street"));
        assertTrue(prompt.contains("רחוב"));
        assertTrue(prompt.contains("station"));
        assertTrue(prompt.contains("תחנה"));
        assertTrue(prompt.contains("wrong answers"));
    }
}

