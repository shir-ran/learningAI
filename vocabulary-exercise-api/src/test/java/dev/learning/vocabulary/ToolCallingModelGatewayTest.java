package dev.learning.vocabulary;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.LongSupplier;

import static org.junit.jupiter.api.Assertions.*;

class ToolCallingModelGatewayTest {

    private final static String bankFixture = """
            {
              "candidates": [{
                "content": {
                  "role": "model",
                  "parts": [{
                    "thoughtSignature": "dGVzdA==",
                    "functionCall": {
                      "name": "lookup_vocabulary_entry",
                      "id": "bank-call-1",
                      "args": {
                        "term": "bank",
                        "language": "English"
                      }
                    }
                  }]
                }
              }]
            }""";

    private final static String finalReply = """
            {
              "contents": [
                {
                  "role": "user",
                  "parts": [
                    {
                      "text": "Create an exercise."
                    }
                  ]
                },
                {
                  "role": "model",
                  "parts": [
                    {
                      "text": "I'll look up that term."
                    },
                    {
                      "thoughtSignature": "dGVzdA==",
                      "functionCall": {
                        "name": "lookup_vocabulary_entry",
                        "id": "bank-call-1",
                        "args": {
                          "term": "bank",
                          "language": "English"
                        }
                      }
                    }
                  ]
                },
                {
                  "role": "user",
                  "parts": [
                    {
                      "functionResponse": {
                        "name": "lookup_vocabulary_entry",
                        "id": "bank-call-1",
                        "response": {
                          "term": "bank",
                          "language": "English",
                          "partOfSpeech": "noun",
                          "definition": "Land beside a river."
                        }
                      }
                    }
                  ]
                }
              ]
            }
            """;

    private final static AgentRunPolicy policy = new AgentRunPolicy(2, 1, Duration.ofSeconds(30), 4_000);

    private final LongSupplier timeSource = new LongSupplier() {
        private long currentTime = 0;

        @Override
        public long getAsLong() {
            return currentTime;
        }

        public void advanceTime(long nanos) {
            currentTime += nanos;
        }
    };

    @Test
    void stopsAfterSecondToolRequestEvenWhenTextPrecedesIt() throws JsonProcessingException {
        var mapper = new ObjectMapper();
        var firstReply = mapper.readTree(bankFixture);
        var secondReply = firstReply.deepCopy();
        var secondReplyParts = (ArrayNode) secondReply.at("/candidates/0/content/parts");
        secondReplyParts.insert(0, mapper.createObjectNode().put("text", "I'll look it up again."));

        var replies = new ArrayDeque<>(List.of(firstReply, secondReply));
        var sentRequests = new ArrayList<JsonNode>();
        ToolCallingModelGateway fakeModel = request -> {
            sentRequests.add(request.deepCopy());
            return replies.removeFirst();
        };

        var bank = new VocabularyLookupArguments("bank", "English");
        var dictionary = new InMemoryVocabularyLookupTool();
        dictionary.addEntry(bank, new VocabularyEntry("bank", "English", "noun", "Land beside a river."));
        var lookups = new ArrayList<VocabularyLookupArguments>();
        VocabularyLookupTool recordingLookup = arguments -> {
            lookups.add(arguments);
            return dictionary.lookup(arguments);
        };


        var agent = new VocabularyExerciseAgent(
                fakeModel, recordingLookup,
                new GeminiToolResponsePayloadBuilder(), new ExercisePromptBuilder(), policy, timeSource);
        var request = new ExerciseRequest("Hebrew", "English", "B1", "bank", "Test the tool limit");

        var failure = assertThrows(IllegalStateException.class, () -> agent.generate(request));

        assertTrue(failure.getMessage().contains("one allowed lookup"));
        assertEquals(2, sentRequests.size());
        assertEquals(List.of(bank), lookups);
    }

    @Test
    void testSend() throws JsonProcessingException {
        var mapper = new ObjectMapper();

        var replies = new ArrayDeque<JsonNode>();
        replies.addLast(mapper.readTree(bankFixture));

        var exerciseJson = """
        {
          "sentence": "We sat on the ________ of the river.",
          "options": ["bank", "roof", "shelf"],
          "correctAnswer": "bank",
          "explanation": "A bank is the land beside a river."
        }
        """;

        var finalReply = mapper.createObjectNode();
        finalReply.putArray("candidates").addObject()
                .putObject("content").put("role", "model")
                .putArray("parts").addObject().put("text", exerciseJson);

        replies.addLast(finalReply);

        var sentRequests = new ArrayList<JsonNode>();

        ToolCallingModelGateway fakeModel = request -> {
            sentRequests.add(request.deepCopy());
            return replies.removeFirst();
        };

        var bank = new VocabularyLookupArguments("bank", "English");
        var dictionary = new InMemoryVocabularyLookupTool();
        dictionary.addEntry(bank, new VocabularyEntry("bank", "English", "noun", "Land beside a river."));
        var lookups = new ArrayList<VocabularyLookupArguments>();
        VocabularyLookupTool recordingLookup = arguments -> {
            lookups.add(arguments);
            return dictionary.lookup(arguments);
        };

        var agent = new VocabularyExerciseAgent(
                fakeModel, recordingLookup,
                new GeminiToolResponsePayloadBuilder(), new ExercisePromptBuilder(), policy, timeSource);
        var request = new ExerciseRequest("Hebrew", "English", "B1", "bank", "test happy path");
        var exercise = agent.generate(request);
        assertEquals("We sat on the ________ of the river.", exercise.sentence());
        assertEquals(List.of("bank", "roof", "shelf"), exercise.options());
        assertEquals("bank", exercise.correctAnswer());
        assertEquals("A bank is the land beside a river.", exercise.explanation());
        assertEquals(2, sentRequests.size());
        assertEquals(List.of(bank), lookups);

        var secondRequest = sentRequests.get(1);

        var originalModelTurn = mapper.readTree(bankFixture)
                .at("/candidates/0/content");
        assertEquals(originalModelTurn, secondRequest.at("/contents/1"));

        assertEquals("Land beside a river.", secondRequest
                .at("/contents/2/parts/0/functionResponse/response/definition")
                .asText());
    }

    @Test
    void throwExceptionForWrongWord() throws JsonProcessingException {
        var mapper = new ObjectMapper();

        var replies = new ArrayDeque<JsonNode>();
        replies.addLast(mapper.readTree(bankFixture));

        var exerciseJson = """
        {
          "sentence": "We sat on the ________ of the river.",
          "options": ["bank", "roof", "shelf"],
          "correctAnswer": "river",
          "explanation": "A bank is the land beside a river."
        }
        """;

        var finalReply = mapper.createObjectNode();
        finalReply.putArray("candidates").addObject()
                .putObject("content").put("role", "model")
                .putArray("parts").addObject().put("text", exerciseJson);

        replies.addLast(finalReply);

        var sentRequests = new ArrayList<JsonNode>();

        ToolCallingModelGateway fakeModel = request -> {
            sentRequests.add(request.deepCopy());
            return replies.removeFirst();
        };

        var bank = new VocabularyLookupArguments("bank", "English");
        var dictionary = new InMemoryVocabularyLookupTool();
        dictionary.addEntry(bank, new VocabularyEntry("bank", "English", "noun", "Land beside a river."));
        var lookups = new ArrayList<VocabularyLookupArguments>();
        VocabularyLookupTool recordingLookup = arguments -> {
            lookups.add(arguments);
            return dictionary.lookup(arguments);
        };

        var agent = new VocabularyExerciseAgent(
                fakeModel, recordingLookup,
                new GeminiToolResponsePayloadBuilder(), new ExercisePromptBuilder(), policy, timeSource);
        var request = new ExerciseRequest("Hebrew", "English", "B1", "bank", "test error in correct answer");
        assertThrows(IllegalStateException.class, ()-> agent.generate(request));
    }

    @Test
    void stopAfterOneRequestAndOneToolWithRestrictivePolicy() throws JsonProcessingException {
        var mapper = new ObjectMapper();
        var firstReply = mapper.readTree(bankFixture);
        var secondReply = firstReply.deepCopy();

        var replies = new ArrayDeque<>(List.of(firstReply, secondReply));
        var sentRequests = new ArrayList<JsonNode>();
        ToolCallingModelGateway fakeModel = request -> {
            sentRequests.add(request.deepCopy());
            return replies.removeFirst();
        };

        var bank = new VocabularyLookupArguments("bank", "English");
        var dictionary = new InMemoryVocabularyLookupTool();
        dictionary.addEntry(bank, new VocabularyEntry("bank", "English", "noun", "Land beside a river."));
        var lookups = new ArrayList<VocabularyLookupArguments>();
        VocabularyLookupTool recordingLookup = arguments -> {
            lookups.add(arguments);
            return dictionary.lookup(arguments);
        };


        AgentRunPolicy restrictivePolicy = new AgentRunPolicy(1, 1, Duration.ofSeconds(30), 4_000);
        var agent = new VocabularyExerciseAgent(
                fakeModel, recordingLookup,
                new GeminiToolResponsePayloadBuilder(), new ExercisePromptBuilder(), restrictivePolicy, timeSource);
        var request = new ExerciseRequest("Hebrew", "English", "B1", "bank", "Test the tool limit");

        var failure = assertThrows(IllegalStateException.class, () -> agent.generate(request));

        assertTrue(failure.getMessage().contains("Exceeded maximum number of model requests: "));
        assertEquals(1, sentRequests.size());
        assertEquals(List.of(bank), lookups);
    }

    @Test
    void allowZeroToolLookupsWithRestrictivePolicy() throws JsonProcessingException {
        var mapper = new ObjectMapper();
        var firstReply = mapper.readTree(bankFixture);
        var secondReply = firstReply.deepCopy();

        var replies = new ArrayDeque<>(List.of(firstReply, secondReply));
        var sentRequests = new ArrayList<JsonNode>();
        ToolCallingModelGateway fakeModel = request -> {
            sentRequests.add(request.deepCopy());
            return replies.removeFirst();
        };

        var bank = new VocabularyLookupArguments("bank", "English");
        var dictionary = new InMemoryVocabularyLookupTool();
        dictionary.addEntry(bank, new VocabularyEntry("bank", "English", "noun", "Land beside a river."));
        var lookups = new ArrayList<VocabularyLookupArguments>();
        VocabularyLookupTool recordingLookup = arguments -> {
            lookups.add(arguments);
            return dictionary.lookup(arguments);
        };


        AgentRunPolicy restrictivePolicy = new AgentRunPolicy(2, 0, Duration.ofSeconds(30), 4_000);
        var agent = new VocabularyExerciseAgent(
                fakeModel, recordingLookup,
                new GeminiToolResponsePayloadBuilder(), new ExercisePromptBuilder(), restrictivePolicy, timeSource);
        var request = new ExerciseRequest("Hebrew", "English", "B1", "bank", "Test the tool limit");

        var failure = assertThrows(IllegalStateException.class, () -> agent.generate(request));

        assertTrue(failure.getMessage().contains("Exceeded maximum number of tool executions: "));
        assertEquals(1, sentRequests.size());
        assertTrue(lookups.isEmpty());
    }

    @Test
    void stopAfterTimeoutWithRestrictivePolicy() throws JsonProcessingException {
        var mapper = new ObjectMapper();
        var firstReply = mapper.readTree(bankFixture);
        var secondReply = firstReply.deepCopy();

        var now = new AtomicLong(0L);
        var replies = new ArrayDeque<>(List.of(firstReply, secondReply));
        var sentRequests = new ArrayList<JsonNode>();
        ToolCallingModelGateway fakeModel = request -> {
            sentRequests.add(request.deepCopy());
            now.set(Duration.ofSeconds(31).toNanos());
            return replies.removeFirst();
        };

        var bank = new VocabularyLookupArguments("bank", "English");
        var dictionary = new InMemoryVocabularyLookupTool();
        dictionary.addEntry(bank, new VocabularyEntry("bank", "English", "noun", "Land beside a river."));
        var lookups = new ArrayList<VocabularyLookupArguments>();
        VocabularyLookupTool recordingLookup = arguments -> {
            lookups.add(arguments);
            return dictionary.lookup(arguments);
        };


        LongSupplier ticker = now::get;
        AgentRunPolicy restrictivePolicy = new AgentRunPolicy(2, 1, Duration.ofSeconds(30), 4_000);
        var agent = new VocabularyExerciseAgent(
                fakeModel, recordingLookup,
                new GeminiToolResponsePayloadBuilder(), new ExercisePromptBuilder(), restrictivePolicy, ticker);
        var request = new ExerciseRequest("Hebrew", "English", "B1", "bank", "Test the tool limit");


        var failure = assertThrows(IllegalStateException.class, () -> agent.generate(request));

        assertTrue(failure.getMessage().contains("Operation timed out"));
        assertEquals(1, sentRequests.size());
        assertTrue(lookups.isEmpty());
    }

    @Test
    void passTokenEstimationWithRestrictivePolicy() throws JsonProcessingException {
        var mapper = new ObjectMapper();

        var replies = new ArrayDeque<JsonNode>();
        replies.addLast(mapper.readTree(bankFixture));

        var exerciseJson = """
        {
          "sentence": "We sat on the ________ of the river.",
          "options": ["bank", "roof", "shelf"],
          "correctAnswer": "bank",
          "explanation": "A bank is the land beside a river."
        }
        """;

        var finalReply = mapper.createObjectNode();
        finalReply.putArray("candidates").addObject()
                .putObject("content").put("role", "model")
                .putArray("parts").addObject().put("text", exerciseJson);

        replies.addLast(finalReply);

        var sentRequests = new ArrayList<JsonNode>();

        ToolCallingModelGateway fakeModel = request -> {
            sentRequests.add(request.deepCopy());
            return replies.removeFirst();
        };

        var bank = new VocabularyLookupArguments("bank", "English");
        var dictionary = new InMemoryVocabularyLookupTool();
        dictionary.addEntry(bank, new VocabularyEntry("bank", "English", "noun", "Land beside a river."));
        var lookups = new ArrayList<VocabularyLookupArguments>();
        VocabularyLookupTool recordingLookup = arguments -> {
            lookups.add(arguments);
            return dictionary.lookup(arguments);
        };

        AgentRunPolicy restrictivePolicy = new AgentRunPolicy(2, 1, Duration.ofSeconds(30), 50);
        var agent = new VocabularyExerciseAgent(
                fakeModel, recordingLookup,
                new GeminiToolResponsePayloadBuilder(), new ExercisePromptBuilder(), restrictivePolicy, timeSource);
        var request = new ExerciseRequest("Hebrew", "English", "B1", "bank", "test happy path");

        var failure = assertThrows(IllegalStateException.class, () -> agent.generate(request));

        assertTrue(failure.getMessage().contains("Exceeded maximum estimated tokens"));
        assertEquals(0, sentRequests.size());
        assertTrue(lookups.isEmpty());
    }

    @Test
    void passTokenEstimationAfterOneRequestWithRestrictivePolicy() throws JsonProcessingException {
        var mapper = new ObjectMapper();

        var replies = new ArrayDeque<JsonNode>();
        replies.addLast(mapper.readTree(bankFixture));

        var exerciseJson = """
        {
          "sentence": "We sat on the ________ of the river.",
          "options": ["bank", "roof", "shelf"],
          "correctAnswer": "bank",
          "explanation": "A bank is the land beside a river."
        }
        """;

        var finalReply = mapper.createObjectNode();
        finalReply.putArray("candidates").addObject()
                .putObject("content").put("role", "model")
                .putArray("parts").addObject().put("text", exerciseJson);

        replies.addLast(finalReply);

        var sentRequests = new ArrayList<JsonNode>();

        ToolCallingModelGateway fakeModel = request -> {
            sentRequests.add(request.deepCopy());
            return replies.removeFirst();
        };

        var bank = new VocabularyLookupArguments("bank", "English");
        var dictionary = new InMemoryVocabularyLookupTool();
        dictionary.addEntry(bank, new VocabularyEntry("bank", "English", "noun", "Land beside a river."));
        var lookups = new ArrayList<VocabularyLookupArguments>();
        VocabularyLookupTool recordingLookup = arguments -> {
            lookups.add(arguments);
            return dictionary.lookup(arguments);
        };

        AgentRunPolicy restrictivePolicy = new AgentRunPolicy(2, 1, Duration.ofSeconds(30), 370);
        var agent = new VocabularyExerciseAgent(
                fakeModel, recordingLookup,
                new GeminiToolResponsePayloadBuilder(), new ExercisePromptBuilder(), restrictivePolicy, timeSource);
        var request = new ExerciseRequest("Hebrew", "English", "B1", "bank", "test happy path");

        var failure = assertThrows(IllegalStateException.class, () -> agent.generate(request));

        assertTrue(failure.getMessage().contains("Exceeded maximum estimated tokens"));
        assertEquals(1, sentRequests.size());
        assertTrue(lookups.isEmpty());
    }


}
