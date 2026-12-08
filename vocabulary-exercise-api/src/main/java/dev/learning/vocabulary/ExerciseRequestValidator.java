package dev.learning.vocabulary;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public final class ExerciseRequestValidator {
    private static final int MIN_COMPLETE_WORDS = 8;
    private static final int MAX_WORDS = 20;
    private static final int MIN_EXAMPLE_WORDS = 3;

    private ExerciseRequestValidator() {
    }

    public static List<String> validate(ExerciseRequest request) {
        List<String> errors = new ArrayList<>();
        if (request == null) {
            return List.of("The request is required.");
        }

        requireText(request.sourceLanguage(), "sourceLanguage", errors);
        requireText(request.targetLanguage(), "targetLanguage", errors);
        requireText(request.exerciseTitle(), "exerciseTitle", errors);
        requireText(request.cefrLevel(), "cefrLevel", errors);
        if (request.gameType() == null) {
            errors.add("gameType is required.");
        }

        List<String> words = request.words();
        if (words == null) {
            errors.add("word list is required.");
            return List.copyOf(errors);
        }
        if (words.stream().anyMatch(word -> word == null || word.isBlank())) {
            errors.add("words must not contain blank values.");
        }

        Set<String> normalizedWords = new HashSet<>();
        for (String word : words) {
            if (word != null && !word.isBlank()
                    && !normalizedWords.add(word.strip().toLowerCase(Locale.ROOT))) {
                errors.add("words must be unique after trimming and case normalization.");
                break;
            }
        }

        if (request.expandExamples()) {
            if (words.size() < MIN_EXAMPLE_WORDS) {
                errors.add("At least 3 example words are required when expandExamples is true.");
            }
            Integer desiredCount = request.desiredTotalWordCount();
            if (desiredCount == null) {
                errors.add("desiredTotalWordCount is required when expandExamples is true.");
            } else {
                if (desiredCount < MIN_COMPLETE_WORDS || desiredCount > MAX_WORDS) {
                    errors.add("desiredTotalWordCount must be between 8 and 20.");
                }
                if (desiredCount < words.size()) {
                    errors.add("desiredTotalWordCount must be at least the number of supplied examples.");
                }
            }
        } else {
            if (words.size() < MIN_COMPLETE_WORDS || words.size() > MAX_WORDS) {
                errors.add("A complete word list must contain between 8 and 20 words.");
            }
            if (request.desiredTotalWordCount() != null) {
                errors.add("desiredTotalWordCount must be omitted when expandExamples is false.");
            }
        }

        return List.copyOf(errors);
    }

    private static void requireText(String value, String field, List<String> errors) {
        if (value == null || value.isBlank()) {
            errors.add(field + " is required and must not be blank.");
        }
    }
}
