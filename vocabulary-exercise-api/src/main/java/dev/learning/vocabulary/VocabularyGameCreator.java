package dev.learning.vocabulary;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.LongSupplier;

/** Coordinates the bounded game-generation flow described by the feature spec. */
public final class VocabularyGameCreator {
    private final ToolCallingModelGateway gateway;
    private final TranslationStore translations;
    private final AgentRunPolicy policy;
    private final LongSupplier timeSource;
    private final ObjectMapper mapper;
    private final VocabularyGamePromptBuilder promptBuilder;
    private final VocabularyBatchToolResponsePayloadBuilder toolResponseBuilder;
    private final VocabularyGameJsonFactory jsonFactory;

    public VocabularyGameCreator(
            ToolCallingModelGateway gateway,
            TranslationStore translations,
            AgentRunPolicy policy,
            LongSupplier timeSource) {
        this.gateway = gateway;
        this.translations = translations;
        this.policy = policy;
        this.timeSource = timeSource;
        this.mapper = new ObjectMapper();
        this.promptBuilder = new VocabularyGamePromptBuilder();
        this.toolResponseBuilder = new VocabularyBatchToolResponsePayloadBuilder(mapper);
        this.jsonFactory = new VocabularyGameJsonFactory(mapper);
    }

    public JsonNode create(ExerciseRequest request) {
        List<String> requestErrors = ExerciseRequestValidator.validate(request);
        if (!requestErrors.isEmpty()) {
            trace("RUN_FAILED", "Creator request validation failed.");
            throw new VocabularyGameCreationException(
                    new IllegalArgumentException("Invalid game request: " + requestErrors));
        }

        RunBudget budget = new RunBudget(policy, timeSource);
        try {
            if (!request.expandExamples()) {
                return createFromCompleteList(request, budget);
            }
            return createFromExamples(request, budget);
        } catch (VocabularyGameCreationException exception) {
            throw exception;
        } catch (RuntimeException exception) {
            trace("RUN_FAILED", exception.getClass().getSimpleName());
            throw new VocabularyGameCreationException(exception);
        }
    }

    private JsonNode createFromCompleteList(ExerciseRequest request, RunBudget budget) {
        VocabularyBatchLookupResult local = translations.lookupBatch(request, request.words());
        if (!local.hasMissingTerms()
                && request.gameType() != GameType.VOCABULARY_QUIZ) {
            return jsonFactory.create(request, orderEntries(request.words(), local.entries()));
        }

        String prompt;
        if (!local.hasMissingTerms()) {
            prompt = promptBuilder.buildQuizFromKnownTranslations(request, local.entries());
        } else {
            prompt = promptBuilder.buildCompleteListPrompt(request, local);
        }
        JsonNode reply = sendTextPrompt(prompt, budget);
        JsonNode game = parseGameJson(reply);
        validateGameOrThrow(game, request, request.words());
        saveMissingTranslations(game, request, local.missingTerms());
        return game;
    }

    private JsonNode createFromExamples(ExerciseRequest request, RunBudget budget) {
        String prompt = promptBuilder.buildExampleExpansionPrompt(request);
        ObjectNode initialPayload = mapper.createObjectNode();
        initialPayload.putArray("contents").addObject().put("role", "user")
                .putArray("parts").addObject().put("text", prompt);
        initialPayload.putArray("tools").addObject().putArray("functionDeclarations")
                .add(VocabularyBatchLookupToolDefinitionLoader.load(mapper));

        JsonNode firstReply = send(initialPayload, budget);
        VocabularyBatchToolRequest toolRequest =
                VocabularyBatchToolCallParser.parse(firstReply, request);
        budget.recordToolExecution();

        List<String> finalWords = toolRequest.arguments().terms();
        VocabularyBatchLookupResult local = translations.lookupBatch(request, finalWords);
        if (!local.hasMissingTerms()
                && request.gameType() != GameType.VOCABULARY_QUIZ) {
            return jsonFactory.create(request, orderEntries(finalWords, local.entries()));
        }

        ObjectNode followUp = toolResponseBuilder.build(
                prompt, toolRequest.modelContent(), toolRequest.functionCall(), local);
        JsonNode finalReply = send(followUp, budget);
        JsonNode game = parseGameJson(finalReply);
        validateGameOrThrow(game, request, finalWords);
        saveMissingTranslations(game, request, local.missingTerms());
        return game;
    }

    private JsonNode sendTextPrompt(String prompt, RunBudget budget) {
        ObjectNode payload = mapper.createObjectNode();
        payload.putArray("contents").addObject().put("role", "user")
                .putArray("parts").addObject().put("text", prompt);
        return send(payload, budget);
    }

    private JsonNode send(JsonNode payload, RunBudget budget) {
        budget.beforeModelRequest(payload);
        JsonNode reply = gateway.send(payload);
        if (reply == null) {
            throw new IllegalStateException("The model returned no response.");
        }
        budget.afterModelResponse(reply);
        trace("MODEL_REQUEST_SENT", "Model response received.");
        return reply;
    }

    private JsonNode parseGameJson(JsonNode reply) {
        JsonNode parts = reply.path("candidates").path(0).path("content").path("parts");
        String responseText = null;
        for (JsonNode part : parts) {
            if (part.has("functionCall")) {
                throw new IllegalStateException("The model requested an unsupported additional tool call.");
            }
            if (part.path("text").isTextual()) {
                responseText = part.path("text").asText();
            }
        }
        if (responseText == null || responseText.isBlank()) {
            throw new IllegalStateException("The model response did not contain game JSON.");
        }
        try {
            return mapper.readTree(responseText);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("The model returned malformed game JSON.", exception);
        }
    }

    private void validateGameOrThrow(JsonNode game, ExerciseRequest request, List<String> words) {
        List<String> errors = VocabularyGameJsonValidator.validate(game, request, words);
        if (!errors.isEmpty()) {
            throw new IllegalStateException("The generated game failed validation: " + errors);
        }
    }

    private void saveMissingTranslations(JsonNode game, ExerciseRequest request,
                                         List<String> missingTerms) {
        if (missingTerms.isEmpty()) {
            return;
        }
        Set<String> missing = new HashSet<>();
        missingTerms.forEach(term -> missing.add(normalize(term)));
        List<TranslationRecord> generated = VocabularyGameJsonValidator
                .extractTranslations(game, request).stream()
                .filter(entry -> missing.contains(normalize(entry.targetWord())))
                .toList();
        if (generated.size() != missing.size()) {
            throw new IllegalStateException("The model did not return a translation for every missing term.");
        }
        try {
            translations.addBatchWithoutReplacing(generated);
        } catch (RuntimeException exception) {
            trace("TRANSLATIONS_NOT_SAVED",
                    "Valid translations could not be persisted: "
                            + exception.getClass().getSimpleName());
        }
    }

    private static List<TranslationRecord> orderEntries(
            List<String> terms,
            List<TranslationRecord> entries) {
        var byNormalizedTerm = new java.util.HashMap<String, TranslationRecord>();
        entries.forEach(entry -> byNormalizedTerm.put(normalize(entry.targetWord()), entry));
        List<TranslationRecord> ordered = new ArrayList<>();
        for (String term : terms) {
            TranslationRecord entry = byNormalizedTerm.get(normalize(term));
            if (entry == null) {
                throw new IllegalStateException("A local translation is missing for a requested term.");
            }
            ordered.add(entry);
        }
        return List.copyOf(ordered);
    }

    private static String normalize(String value) {
        return value.strip().toLowerCase(Locale.ROOT);
    }

    private void trace(String event, String message) {
        System.out.println("[" + event + "] " + message);
    }

    private static final class RunBudget {
        private final AgentRunPolicy policy;
        private final LongSupplier timeSource;
        private final long startedAt;
        private int modelRequests;
        private int toolExecutions;
        private int estimatedTokens;

        private RunBudget(AgentRunPolicy policy, LongSupplier timeSource) {
            this.policy = policy;
            this.timeSource = timeSource;
            this.startedAt = timeSource.getAsLong();
        }

        private void beforeModelRequest(JsonNode payload) {
            ensureTimeRemaining();
            if (modelRequests >= policy.maxModelRequests()) {
                throw new IllegalStateException("The model-request limit was reached.");
            }
            estimatedTokens += estimateTokens(payload.toString());
            if (estimatedTokens > policy.maxEstimatedTokens()) {
                throw new IllegalStateException("The estimated-token limit was reached.");
            }
            modelRequests++;
        }

        private void afterModelResponse(JsonNode response) {
            estimatedTokens += estimateTokens(response.toString());
            if (estimatedTokens > policy.maxEstimatedTokens()) {
                throw new IllegalStateException("The estimated-token limit was reached.");
            }
        }

        private void recordToolExecution() {
            ensureTimeRemaining();
            if (toolExecutions >= policy.maxToolExecutions()) {
                throw new IllegalStateException("The tool-execution limit was reached.");
            }
            toolExecutions++;
        }

        private void ensureTimeRemaining() {
            Duration timeout = policy.timeout();
            if (timeSource.getAsLong() - startedAt > timeout.toNanos()) {
                throw new IllegalStateException("The game-generation run timed out.");
            }
        }

        private int estimateTokens(String serialized) {
            return (serialized.length() + 3) / 4;
        }
    }
}
