package dev.learning.vocabulary;

import com.fasterxml.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public final class VocabularyGameJsonValidator {
    private VocabularyGameJsonValidator() {
    }

    public static List<String> validate(
            JsonNode game,
            ExerciseRequest request,
            List<String> expectedWords) {
        List<String> errors = new ArrayList<>();
        if (game == null || !game.isObject()) {
            return List.of("The model response must be a JSON object.");
        }
        if (!request.gameType().jsonName().equals(game.path("game_type").asText())) {
            errors.add("game_type does not match the request.");
        }
        if (!VocabularyGameJsonFactory.subject(request).equals(game.path("subject").asText())) {
            errors.add("subject does not match the requested exercise title.");
        }
        JsonNode items = game.path("items");
        if (items == null || items.isMissingNode()) {
            errors.add("missing items array.");
        } else {
            if (!items.isArray()) {
                errors.add("items must be an array.");
            } else {
                if (items.size() != expectedWords.size()) {
                    errors.add("items must contain exactly one item per word in the final list.");
                }
                Set<String> expected = normalizedSet(expectedWords);
                Set<String> found = new HashSet<>();
                for (JsonNode item : items) {
                    if (!item.isObject()) {
                        errors.add("Each item must be a JSON object.");
                        continue;
                    }
                    String targetWord;
                    String translation;
                    switch (request.gameType()) {
                        case MATCHING_CARDS -> {
                            targetWord = item.path("word").asText(null);
                            translation = item.path("translation").asText(null);
                        }
                        case WORD_SCRAMBLE -> {
                            targetWord = item.path("correct_answer").asText(null);
                            translation = item.path("clue").asText(null);
                        }
                        case VOCABULARY_QUIZ -> {
                            targetWord = item.path("question").asText(null);
                            translation = item.path("correct_answer").asText(null);
                            validateWrongAnswers(item.path("wrong_answers"), translation, errors);
                        }
                        default -> throw new IllegalStateException("Unsupported game type: " + request.gameType());
                    }
                    if (targetWord == null || targetWord.isBlank()) {
                        errors.add("Every item must contain its target-language word.");
                    } else {
                        String normalizedWord = normalize(targetWord);
                        if (!expected.contains(normalizedWord)) {
                            errors.add("The game contains a word that is not in the final word list: " + targetWord);
                        }
                        if (!found.add(normalizedWord)) {
                            errors.add("Each final-list word must appear in exactly one game item: " + targetWord);
                        }
                    }
                    if (translation == null || translation.isBlank()) {
                        errors.add("Every item must contain a source-language translation.");
                    }
                }
                if (!found.containsAll(expected)) {
                    errors.add("The game is missing one or more words from the final list.");
                }
            }
        }

        return List.copyOf(errors);
    }

    public static List<TranslationRecord> extractTranslations(
            JsonNode game,
            ExerciseRequest request) {
        List<TranslationRecord> records = new ArrayList<>();
        for (JsonNode item : game.path("items")) {
            String word;
            String translation;
            switch (request.gameType()) {
                case MATCHING_CARDS -> {
                    word = item.path("word").asText();
                    translation = item.path("translation").asText();
                }
                case WORD_SCRAMBLE -> {
                    word = item.path("correct_answer").asText();
                    translation = item.path("clue").asText();
                }
                case VOCABULARY_QUIZ -> {
                    word = item.path("question").asText();
                    translation = item.path("correct_answer").asText();
                }
                default -> throw new IllegalStateException("Unsupported game type: " + request.gameType());
            }
            records.add(new TranslationRecord(
                    word, translation, request.sourceLanguage(), request.targetLanguage(),
                    request.cefrLevel(), request.exerciseTitle()));
        }
        return List.copyOf(records);
    }

    private static void validateWrongAnswers(JsonNode wrongAnswers, String correctAnswer,
                                             List<String> errors) {
        if (!wrongAnswers.isArray() || wrongAnswers.size() != 3) {
            errors.add("Each vocabulary quiz item must contain exactly three wrong_answers.");
            return;
        }
        Set<String> seen = new HashSet<>();
        if (correctAnswer != null) {
            seen.add(normalize(correctAnswer));
        }
        for (JsonNode answer : wrongAnswers) {
            if (!answer.isTextual() || answer.asText().isBlank()) {
                errors.add("Wrong answers must be nonblank source-language strings.");
            } else if (!seen.add(normalize(answer.asText()))) {
                errors.add("Wrong answers must be distinct from each other and the correct answer.");
            }
        }
    }

    private static Set<String> normalizedSet(List<String> words) {
        Set<String> result = new HashSet<>();
        words.forEach(word -> result.add(normalize(word)));
        return result;
    }

    private static String normalize(String value) {
        return value.strip().toLowerCase(Locale.ROOT);
    }
}
