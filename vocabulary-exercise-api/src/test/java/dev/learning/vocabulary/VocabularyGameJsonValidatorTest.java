package dev.learning.vocabulary;

import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class VocabularyGameJsonValidatorTest {
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final String TITLE = "Travel around a city";
    private static final List<String> WORDS = List.of("street", "station", "ticket",
            "platform", "bridge", "taxi", "metro", "bus");

    // ── envelope checks ──────────────────────────────────────────────────────

    @Test
    void rejectsMissingItemsArray() {
        ObjectNode game = MAPPER.createObjectNode();
        game.put("game_type", "matching_cards");
        game.put("subject", "Vocabulary: " + TITLE);

        List<String> errors = validate(game, GameType.MATCHING_CARDS, WORDS);

        assertTrue(errors.stream().anyMatch(e -> e.contains("missing items array")));
    }

    @Test
    void rejectsGameTypeMismatch() {
        ObjectNode game = validMatchingCardsGame(WORDS);
        game.put("game_type", "word_scramble");   // wrong type

        List<String> errors = validate(game, GameType.MATCHING_CARDS, WORDS);

        assertTrue(errors.stream().anyMatch(e -> e.contains("game_type")));
    }

    @Test
    void rejectsWrongSubjectForNonQuiz() {
        ObjectNode game = validMatchingCardsGame(WORDS);
        game.put("subject", "Vocabulary Quiz: " + TITLE);  // quiz prefix on non-quiz

        List<String> errors = validate(game, GameType.MATCHING_CARDS, WORDS);

        assertTrue(errors.stream().anyMatch(e -> e.contains("subject")));
    }

    @Test
    void rejectsWrongSubjectForQuiz() {
        ObjectNode game = validQuizGame(WORDS);
        game.put("subject", "Vocabulary: " + TITLE);  // non-quiz prefix on quiz

        List<String> errors = validate(game, GameType.VOCABULARY_QUIZ, WORDS);

        assertTrue(errors.stream().anyMatch(e -> e.contains("subject")));
    }

    @Test
    void rejectsItemCountTooFew() {
        // game has 7 items but expected list has 8
        ObjectNode game = validMatchingCardsGame(WORDS.subList(0, 7));
        game.put("subject", "Vocabulary: " + TITLE);

        List<String> errors = validate(game, GameType.MATCHING_CARDS, WORDS);

        assertTrue(errors.stream().anyMatch(e -> e.contains("exactly one item per word")));
    }

    @Test
    void rejectsItemCountTooMany() {
        // game has 8 items but expected list has 7
        ObjectNode game = validMatchingCardsGame(WORDS);

        List<String> errors = validate(game, GameType.MATCHING_CARDS, WORDS.subList(0, 7));

        assertTrue(errors.stream().anyMatch(e -> e.contains("exactly one item per word")));
    }

    // ── per-item word checks ──────────────────────────────────────────────────

    @Test
    void rejectsWordNotInExpectedList() {
        ObjectNode game = validMatchingCardsGame(WORDS);
        // replace the last item's word with something not in the expected list
        ((ObjectNode) game.path("items").get(7)).put("word", "unknown_word");

        List<String> errors = validate(game, GameType.MATCHING_CARDS, WORDS);

        assertTrue(errors.stream().anyMatch(e -> e.contains("not in the final word list")));
    }

    @Test
    void rejectsDuplicateWordInItems() {
        ObjectNode game = validMatchingCardsGame(WORDS);
        // set last item's word to be the same as the first
        ((ObjectNode) game.path("items").get(7)).put("word", WORDS.getFirst());

        List<String> errors = validate(game, GameType.MATCHING_CARDS, WORDS);

        assertTrue(errors.stream().anyMatch(e -> e.contains("exactly one game item")));
    }

    @Test
    void rejectsMissingTranslationField() {
        ObjectNode game = validMatchingCardsGame(WORDS);
        ((ObjectNode) game.path("items").get(0)).remove("translation");

        List<String> errors = validate(game, GameType.MATCHING_CARDS, WORDS);

        assertTrue(errors.stream().anyMatch(e -> e.contains("source-language translation")));
    }

    // ── quiz wrong-answer checks ──────────────────────────────────────────────

    @Test
    void rejectsWrongAnswerCountNot3() {
        ObjectNode game = validQuizGame(WORDS);
        ((ObjectNode) game.path("items").get(0))
                .putArray("wrong_answers").add("only-one");

        List<String> errors = validate(game, GameType.VOCABULARY_QUIZ, WORDS);

        assertTrue(errors.stream().anyMatch(e -> e.contains("exactly three wrong_answers")));
    }

    @Test
    void rejectsBlankWrongAnswer() {
        ObjectNode game = validQuizGame(WORDS);
        ArrayNode wrong = (ArrayNode) game.path("items").get(0).path("wrong_answers");
        wrong.set(0, MAPPER.getNodeFactory().textNode("   "));

        List<String> errors = validate(game, GameType.VOCABULARY_QUIZ, WORDS);

        assertTrue(errors.stream().anyMatch(e -> e.contains("nonblank")));
    }

    @Test
    void rejectsWrongAnswerDuplicates() {
        ObjectNode game = validQuizGame(WORDS);
        ArrayNode wrong = (ArrayNode) game.path("items").get(0).path("wrong_answers");
        String dup = wrong.get(0).asText();
        wrong.set(1, MAPPER.getNodeFactory().textNode(dup));  // duplicate

        List<String> errors = validate(game, GameType.VOCABULARY_QUIZ, WORDS);

        assertTrue(errors.stream().anyMatch(e -> e.contains("distinct")));
    }

    @Test
    void rejectsWrongAnswerMatchingCorrectAnswerAfterNormalization() {
        ObjectNode game = validQuizGame(WORDS);
        ObjectNode item = (ObjectNode) game.path("items").get(0);
        String correct = item.path("correct_answer").asText();
        // set one wrong answer to the correct answer in a different case
        ArrayNode wrong = (ArrayNode) item.path("wrong_answers");
        wrong.set(0, MAPPER.getNodeFactory().textNode(correct.toUpperCase()));

        List<String> errors = validate(game, GameType.VOCABULARY_QUIZ, WORDS);

        assertTrue(errors.stream().anyMatch(e -> e.contains("distinct")));
    }

    // ── extractTranslations ───────────────────────────────────────────────────

    @Test
    void extractTranslationsMatchingCards() {
        ObjectNode game = validMatchingCardsGame(WORDS);
        ExerciseRequest request = request(GameType.MATCHING_CARDS);

        List<TranslationRecord> records = VocabularyGameJsonValidator.extractTranslations(game, request);

        assertEquals(WORDS.size(), records.size());
        assertEquals("street", records.getFirst().targetWord());
        assertEquals("xlat-street", records.getFirst().sourceTranslation());
        assertEquals(TITLE, records.getFirst().exerciseTitle());
    }

    @Test
    void extractTranslationsWordScramble() {
        ObjectNode game = validWordScrambleGame(WORDS);
        ExerciseRequest request = request(GameType.WORD_SCRAMBLE);

        List<TranslationRecord> records = VocabularyGameJsonValidator.extractTranslations(game, request);

        assertEquals(WORDS.size(), records.size());
        assertEquals("street", records.getFirst().targetWord());
        assertEquals("xlat-street", records.getFirst().sourceTranslation());
    }

    @Test
    void extractTranslationsVocabularyQuiz() {
        ObjectNode game = validQuizGame(WORDS);
        ExerciseRequest request = request(GameType.VOCABULARY_QUIZ);

        List<TranslationRecord> records = VocabularyGameJsonValidator.extractTranslations(game, request);

        assertEquals(WORDS.size(), records.size());
        assertEquals("street", records.getFirst().targetWord());
        assertEquals("xlat-street", records.getFirst().sourceTranslation());
    }

    // ── helpers ───────────────────────────────────────────────────────────────

    private static List<String> validate(ObjectNode game, GameType type, List<String> words) {
        return VocabularyGameJsonValidator.validate(game, request(type), words);
    }

    private static ExerciseRequest request(GameType type) {
        return new ExerciseRequest("Hebrew", "English", TITLE, WORDS, false, null, "B1", type);
    }

    private static ObjectNode validMatchingCardsGame(List<String> words) {
        ObjectNode game = MAPPER.createObjectNode();
        game.put("game_type", "matching_cards");
        game.put("subject", "Vocabulary: " + TITLE);
        ArrayNode items = game.putArray("items");
        for (String word : words) {
            ObjectNode item = items.addObject();
            item.put("word", word);
            item.put("translation", "xlat-" + word);
        }
        return game;
    }

    private static ObjectNode validWordScrambleGame(List<String> words) {
        ObjectNode game = MAPPER.createObjectNode();
        game.put("game_type", "word_scramble");
        game.put("subject", "Vocabulary: " + TITLE);
        ArrayNode items = game.putArray("items");
        for (String word : words) {
            ObjectNode item = items.addObject();
            item.put("correct_answer", word);
            item.put("clue", "xlat-" + word);
        }
        return game;
    }

    private static ObjectNode validQuizGame(List<String> words) {
        ObjectNode game = MAPPER.createObjectNode();
        game.put("game_type", "vocabulary_quiz");
        game.put("subject", "Vocabulary Quiz: " + TITLE);
        ArrayNode items = game.putArray("items");
        for (String word : words) {
            ObjectNode item = items.addObject();
            item.put("question", word);
            item.put("correct_answer", "xlat-" + word);
            item.putArray("wrong_answers")
                    .add("wrong-a-" + word)
                    .add("wrong-b-" + word)
                    .add("wrong-c-" + word);
        }
        return game;
    }
}
