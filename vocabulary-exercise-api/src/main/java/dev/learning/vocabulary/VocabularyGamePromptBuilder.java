package dev.learning.vocabulary;

import java.util.List;
import java.util.stream.Collectors;

public final class VocabularyGamePromptBuilder {
    public String buildCompleteListPrompt(
            ExerciseRequest request,
            VocabularyBatchLookupResult translations) {
        StringBuilder prompt = new StringBuilder(commonInstructions(request));
        prompt.append("The creator supplied the complete word list; do not add or remove words.\n");
        prompt.append("Creator words: ").append(formatWords(request.words())).append("\n");
        prompt.append("Translations already available: ")
                .append(formatEntries(translations.entries())).append("\n");
        prompt.append("Translations missing from the local map: ")
                .append(formatWords(translations.missingTerms())).append("\n");
        prompt.append("For missing terms, create a suitable source-language translation using the exercise context. ");
        prompt.append("Return only the complete game JSON in the requested schema. ");
        prompt.append("Include each missing term's generated translation in its normal translation field.");
        return prompt.toString();
    }

    public String buildExampleExpansionPrompt(ExerciseRequest request) {
        StringBuilder prompt = new StringBuilder(commonInstructions(request));
        prompt.append("The creator supplied examples, not a complete list.\n");
        prompt.append("Examples that must be retained: ").append(formatWords(request.words())).append("\n");
        prompt.append("Complete the list to exactly ").append(request.desiredTotalWordCount())
                .append(" unique target-language words. All words must fit the title/context and CEFR level.\n");
        prompt.append("Then request exactly one lookup_vocabulary_entries tool call with the complete word list in its terms array. ");
        prompt.append("After receiving the lookup, create source-language translations for missing terms. ");
        prompt.append("Return the complete game JSON in the requested schema when asked to continue.");
        return prompt.toString();
    }

    public String buildQuizFromKnownTranslations(
            ExerciseRequest request,
            List<TranslationRecord> translations) {
        StringBuilder prompt = new StringBuilder(commonInstructions(request));
        prompt.append("Create the vocabulary quiz JSON for exactly these words and translations.\n");
        prompt.append(formatEntries(translations)).append("\n");
        prompt.append("Return exactly one item per word. Give each item exactly three plausible, distinct wrong answers in the source language.");
        return prompt.toString();
    }

    private String commonInstructions(ExerciseRequest request) {
        return """
                You create a vocabulary game for a game creator.
                The source language is %s; translations must be written in this language.
                The target language is %s; vocabulary words must be written in this language.
                The exercise title/context is: %s
                The learner's CEFR level is: %s
                Requested game type: %s

                Output requirements:
                - Return valid JSON only, with no markdown or surrounding commentary.
                - Use the requested game_type exactly: %s.
                - Use subject "%s".
                - The top-level JSON object must contain exactly these keys: "game_type", "subject", and "items".
                - "items" is always the array of game items. Never use the game type name (such as "vocabulary_quiz") as an array key.
                - Include one item per final vocabulary word.
                - For matching_cards, each item has word (target language) and translation (source language).
                - For word_scramble, each item has correct_answer (target language) and clue (source language).
                - For vocabulary_quiz, each item's question is exactly the target-language vocabulary word itself, not a sentence or clue. Each item also has correct_answer (source-language translation) and exactly three distinct wrong_answers (source language).
                - Required vocabulary_quiz shape: {"game_type":"vocabulary_quiz","subject":"...","items":[{"question":"target-language word","correct_answer":"source-language translation","wrong_answers":["option 1","option 2","option 3"]}]}
                - Every supplied example or complete-list word must appear exactly once.
                - Keep target-language words unique and appropriate to the requested context and level.
                """.formatted(request.sourceLanguage(), request.targetLanguage(),
                request.exerciseTitle(), request.cefrLevel(), request.gameType().jsonName(),
                request.gameType().jsonName(), VocabularyGameJsonFactory.subject(request));
    }

    private String formatEntries(List<TranslationRecord> entries) {
        if (entries.isEmpty()) {
            return "[]";
        }
        return entries.stream()
                .map(entry -> "{word=%s, translation=%s}".formatted(
                        entry.targetWord(), entry.sourceTranslation()))
                .collect(Collectors.joining(", ", "[", "]"));
    }

    private String formatWords(List<String> words) {
        return words.stream().collect(Collectors.joining(", ", "[", "]"));
    }
}
