package dev.learning.vocabulary;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class VocabularyGameCreatorTest {
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final String TITLE = "Travel around a city";
    private static final List<String> COMPLETE_WORDS = words(8);
    private static final AgentRunPolicy POLICY =
            new AgentRunPolicy(2, 1, Duration.ofSeconds(30), 100_000);

    @Test
    void completeMatchingGameUsesMapWithoutModelRequest() {
        var map = mapWith(COMPLETE_WORDS);
        var gateway = new FakeGateway();
        var creator = creator(gateway, map, POLICY);

        JsonNode game = creator.create(request(GameType.MATCHING_CARDS, COMPLETE_WORDS, false, null));

        assertEquals("matching_cards", game.path("game_type").asText());
        assertEquals(8, game.path("items").size());
        assertEquals(0, gateway.requests.size());
    }

    @Test
    void completeQuizUsesOneModelRequestWhenTranslationsAreLocal() {
        var request = request(GameType.VOCABULARY_QUIZ, COMPLETE_WORDS, false, null);
        var map = mapWith(COMPLETE_WORDS);
        var gateway = new FakeGateway(textReply(quizJson(request, COMPLETE_WORDS)));

        JsonNode game = creator(gateway, map, POLICY).create(request);

        assertEquals("vocabulary_quiz", game.path("game_type").asText());
        assertEquals(8, game.path("items").size());
        assertEquals(3, game.path("items").get(0).path("wrong_answers").size());
        assertEquals(1, gateway.requests.size());
    }

    @Test
    void completeListWithMissingTranslationUsesOneModelRequestAndSavesTheResult() {
        var request = request(GameType.MATCHING_CARDS, COMPLETE_WORDS, false, null);
        var map = mapWith(COMPLETE_WORDS.subList(0, 7));
        List<TranslationRecord> allTranslations = records(COMPLETE_WORDS, TITLE);
        var game = new VocabularyGameJsonFactory(MAPPER).create(request, allTranslations);
        var gateway = new FakeGateway(textReply(game));

        JsonNode result = creator(gateway, map, POLICY).create(request);

        assertEquals(8, result.path("items").size());
        assertEquals(1, gateway.requests.size());
        var missingKey = new TranslationKey("term8", "Hebrew", "English", "B1");
        assertEquals("translation-term8", map.find(missingKey, TITLE).orElseThrow().sourceTranslation());

        creator(gateway, map, POLICY).create(request);
        assertEquals(1, gateway.requests.size(),
                "The later request should reuse the generated local translation.");
    }

    @Test
    void exampleModeNonQuizUsesOneBatchToolAndJavaBuildsTheGameWhenAllTranslationsExist() {
        List<String> completedWords = words(8);
        var request = request(GameType.WORD_SCRAMBLE, words(3), true, 8);
        var map = mapWith(completedWords);
        var gateway = new FakeGateway(batchToolReply(completedWords));

        JsonNode game = creator(gateway, map, POLICY).create(request);

        assertEquals("word_scramble", game.path("game_type").asText());
        assertEquals(8, game.path("items").size());
        assertEquals(1, gateway.requests.size());
        assertEquals(1, gateway.requests.getFirst().path("tools").path(0)
                .path("functionDeclarations").size());
    }

    @Test
    void exampleModeQuizUsesTwoModelRequestsAndOneBatchLookup() {
        List<String> completedWords = words(8);
        var request = request(GameType.VOCABULARY_QUIZ, words(3), true, 8);
        var map = mapWith(completedWords);
        var gateway = new FakeGateway(
                batchToolReply(completedWords),
                textReply(quizJson(request, completedWords)));

        JsonNode game = creator(gateway, map, POLICY).create(request);

        assertEquals(8, game.path("items").size());
        assertEquals(2, gateway.requests.size());
        assertEquals("lookup_vocabulary_entries",
                gateway.requests.get(0).path("tools").path(0)
                        .path("functionDeclarations").path(0).path("name").asText());
        assertEquals("functionResponse", gateway.requests.get(1)
                .path("contents").path(2).path("parts").path(0).fieldNames().next());
    }

    @Test
    void exampleModeWithMissingTranslationsUsesTwoRequestsAndAddsWithoutReplacing() {
        List<String> completedWords = words(8);
        var request = request(GameType.MATCHING_CARDS, words(3), true, 8);
        var map = mapWith(completedWords.subList(0, 7));
        var gateway = new FakeGateway(
                batchToolReply(completedWords),
                textReply(new VocabularyGameJsonFactory(MAPPER)
                        .create(request, records(completedWords, TITLE))));

        JsonNode game = creator(gateway, map, POLICY).create(request);

        assertEquals(8, game.path("items").size());
        assertEquals(2, gateway.requests.size());
        var key = new TranslationKey("term8", "Hebrew", "English", "B1");
        assertEquals(1, map.valuesFor(key).size());
        assertEquals("translation-term8", map.find(key, TITLE).orElseThrow().sourceTranslation());
    }

    @Test
    void exampleModeFailsBeforeSecondModelCallWhenRunPolicyOnlyAllowsOneRequest() {
        var request = request(GameType.VOCABULARY_QUIZ, words(3), true, 8);
        var gateway = new FakeGateway(batchToolReply(words(8)));
        var oneRequestPolicy = new AgentRunPolicy(1, 1, Duration.ofSeconds(30), 100_000);

        var failure = assertThrows(VocabularyGameCreationException.class,
                () -> creator(gateway, mapWith(words(8)), oneRequestPolicy).create(request));

        assertEquals("The game could not be created. Please try again later.", failure.getMessage());
        assertEquals(1, gateway.requests.size());
    }

    @Test
    void rejectsGameJsonWithInvalidWrongAnswers() {
        var request = request(GameType.VOCABULARY_QUIZ, words(8), false, null);
        var invalidGame = quizJson(request, words(8));
        ((ObjectNode) invalidGame.path("items").get(0)).putArray("wrong_answers")
                .add("translation-term1").add("translation-term1").add("translation-term1");
        var gateway = new FakeGateway(textReply(invalidGame));

        assertThrows(VocabularyGameCreationException.class,
                () -> creator(gateway, mapWith(words(8)), POLICY).create(request));
    }

    @Test
    void modelFailureIsReportedWithTheFriendlyCreatorMessage() {
        var request = request(GameType.VOCABULARY_QUIZ, COMPLETE_WORDS, false, null);
        ToolCallingModelGateway failingGateway = payload -> {
            throw new IllegalStateException("provider response body must not be shown");
        };

        var failure = assertThrows(VocabularyGameCreationException.class,
                () -> creator(failingGateway, mapWith(COMPLETE_WORDS), POLICY)
                        .create(request));
        assertEquals("The game could not be created. Please try again later.", failure.getMessage());
    }

    @Test
    void saveFailureAfterValidGameStillReturnsTheGame() {
        var request = request(GameType.MATCHING_CARDS, COMPLETE_WORDS, false, null);
        // Provide 7 of 8 words so one translation is missing and the save path is exercised.
        ContextAwareTranslationMap backing = mapWith(COMPLETE_WORDS.subList(0, 7));
        TranslationStore failingStore = new TranslationStore() {
            @Override
            public VocabularyBatchLookupResult lookupBatch(ExerciseRequest req, List<String> terms) {
                return backing.lookupBatch(req, terms);
            }
            @Override
            public void addBatchWithoutReplacing(List<TranslationRecord> recs) {
                throw new RuntimeException("simulated storage failure");
            }
        };
        var gameJson = new VocabularyGameJsonFactory(MAPPER)
                .create(request, records(COMPLETE_WORDS, TITLE));
        var gateway = new FakeGateway(textReply(gameJson));

        JsonNode result = creator(gateway, failingStore, POLICY).create(request);

        assertEquals("matching_cards", result.path("game_type").asText());
        assertEquals(8, result.path("items").size());
        assertEquals(1, gateway.requests.size());
    }

    @Test
    void exampleModeWithMissingTranslationsReusesSavedTranslationOnNextRequest() {
        List<String> completedWords = words(8);
        var request = request(GameType.MATCHING_CARDS, words(3), true, 8);
        var map = mapWith(completedWords.subList(0, 7));
        var allRecords = records(completedWords, TITLE);
        var gameJson = new VocabularyGameJsonFactory(MAPPER).create(request, allRecords);

        // First call: AI expands examples, one translation is missing and gets saved.
        var gateway = new FakeGateway(batchToolReply(completedWords), textReply(gameJson));
        creator(gateway, map, POLICY).create(request);
        assertEquals(2, gateway.requests.size());

        // Second call: all translations are now local; non-quiz type means zero model requests.
        var gateway2 = new FakeGateway(batchToolReply(completedWords));
        creator(gateway2, map, POLICY).create(request);
        assertEquals(1, gateway2.requests.size(),
                "Second request must reuse the saved translation; no second model call.");
    }

    private static VocabularyGameCreator creator(
            ToolCallingModelGateway gateway,
            ContextAwareTranslationMap map,
            AgentRunPolicy policy) {
        return new VocabularyGameCreator(gateway, map, policy, () -> 0L);
    }

    private static VocabularyGameCreator creator(
            ToolCallingModelGateway gateway,
            TranslationStore store,
            AgentRunPolicy policy) {
        return new VocabularyGameCreator(gateway, store, policy, () -> 0L);
    }

    private static ExerciseRequest request(
            GameType type, List<String> words, boolean expand, Integer desiredTotal) {
        return new ExerciseRequest("Hebrew", "English", TITLE, words, expand,
                desiredTotal, "B1", type);
    }

    private static ContextAwareTranslationMap mapWith(List<String> words) {
        var map = new ContextAwareTranslationMap();
        map.addBatchWithoutReplacing(records(words, TITLE));
        return map;
    }

    private static List<TranslationRecord> records(List<String> words, String title) {
        return words.stream()
                .map(word -> new TranslationRecord(word, "translation-" + word,
                        "Hebrew", "English", "B1", title))
                .toList();
    }

    private static JsonNode quizJson(ExerciseRequest request, List<String> words) {
        ObjectNode game = MAPPER.createObjectNode();
        game.put("game_type", GameType.VOCABULARY_QUIZ.jsonName());
        game.put("subject", VocabularyGameJsonFactory.subject(request));
        var items = game.putArray("items");
        for (String word : words) {
            ObjectNode item = items.addObject();
            item.put("question", word);
            item.put("correct_answer", "translation-" + word);
            item.putArray("wrong_answers")
                    .add("wrong-a-" + word)
                    .add("wrong-b-" + word)
                    .add("wrong-c-" + word);
        }
        return game;
    }

    private static JsonNode textReply(JsonNode game) {
        ObjectNode reply = MAPPER.createObjectNode();
        reply.putArray("candidates").addObject()
                .putObject("content").put("role", "model")
                .putArray("parts").addObject().put("text", game.toString());
        return reply;
    }

    private static JsonNode batchToolReply(List<String> terms) {
        ObjectNode reply = MAPPER.createObjectNode();
        ObjectNode call = reply.putArray("candidates").addObject()
                .putObject("content").put("role", "model")
                .putArray("parts").addObject()
                .putObject("functionCall");
        call.put("name", "lookup_vocabulary_entries");
        call.put("id", "batch-call-1");
        var args = call.putObject("args");
        var termArray = args.putArray("terms");
        terms.forEach(termArray::add);
        return reply;
    }

    private static List<String> words(int count) {
        return java.util.stream.IntStream.rangeClosed(1, count)
                .mapToObj(index -> "term" + index)
                .toList();
    }

    private static final class FakeGateway implements ToolCallingModelGateway {
        private final ArrayDeque<JsonNode> replies = new ArrayDeque<>();
        private final List<JsonNode> requests = new ArrayList<>();

        private FakeGateway(JsonNode... replies) {
            this.replies.addAll(List.of(replies));
        }

        @Override
        public JsonNode send(JsonNode request) {
            requests.add(request.deepCopy());
            return replies.removeFirst();
        }
    }
}
