package dev.learning.vocabulary;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.List;
import java.util.Optional;
import java.util.function.LongSupplier;

import static dev.learning.vocabulary.ExerciseValidator.validExercise;

public class VocabularyExerciseAgent {
    private final ToolCallingModelGateway gateway;
    private final VocabularyLookupTool lookupTool;

    private final ObjectMapper mapper = new ObjectMapper();

    private final GeminiToolResponsePayloadBuilder payloadBuilder;
    private final ExercisePromptBuilder promptBuilder;
    private final AgentRunPolicy policy;
    private final LongSupplier timeSource;

    public VocabularyExerciseAgent(ToolCallingModelGateway gateway, VocabularyLookupTool lookupTool, GeminiToolResponsePayloadBuilder payloadBuilder, ExercisePromptBuilder promptBuilder, AgentRunPolicy policy, LongSupplier timeSource) {
        this.gateway = gateway;
        this.lookupTool = lookupTool;
        this.payloadBuilder = payloadBuilder;
        this.promptBuilder = promptBuilder;
        this.policy = policy;
        this.timeSource = timeSource;
    }

    public Exercise generate(ExerciseRequest request) {
        long startTime = timeSource.getAsLong();
        int estimatedTokens = 0;
        int modelRequests = 0;
        int toolExecutions = 0;
        String prompt = promptBuilder.build(request.nativeLanguage(), request.targetLanguage(), request.cefrLevel(), request.targetWord());
        var payload = mapper.createObjectNode();
        payload.putArray("contents").addObject().putArray("parts").addObject().put("text", prompt);
        var toolJsonNode = VocabularyLookupToolDefinitionLoader.load(mapper);
        payload.putArray("tools").addObject().putArray("functionDeclarations").add(toolJsonNode);

        if (modelRequests >= policy.maxModelRequests()) {
            trace("RUN_FAILED", "Exceeded maximum number of model requests: " + policy.maxModelRequests());
            throw new IllegalStateException("Exceeded maximum number of model requests: " + policy.maxModelRequests());
        }


        // Check for timeout
        if ((timeSource.getAsLong() - startTime) > policy.timeout().toNanos()) {
            trace("RUN_FAILED", "Operation timed out");
            throw new IllegalStateException("Operation timed out");
        }
        estimatedTokens += estimateTokens(payload.toString());
        if (estimatedTokens > policy.maxEstimatedTokens()) {
            trace("RUN_FAILED", "Exceeded maximum estimated tokens: " + policy.maxEstimatedTokens());
            throw new IllegalStateException("Exceeded maximum estimated tokens: " + policy.maxEstimatedTokens());
        }
        modelRequests++;
        var firstReply = gateway.send(payload);
        trace("MODEL_REQUEST_SENT", "Model request sent successfully.");
        estimatedTokens += estimateTokens(firstReply.toString());
        if (estimatedTokens > policy.maxEstimatedTokens()) {
            trace("RUN_FAILED", "Exceeded maximum estimated tokens: " + policy.maxEstimatedTokens());
            throw new IllegalStateException("Exceeded maximum estimated tokens: " + policy.maxEstimatedTokens());
        }
        Optional<VocabularyToolRequest> toolRequest = VocabularyToolCallParser.parse(firstReply.toString());
        if (toolRequest.isEmpty()) {
            trace("RUN_FAILED", "Model response does not contain a tool request");
            throw new IllegalStateException("Model response does not contain a tool request");
        }
        var modelResponse = toolRequest.get();
        var args = modelResponse.arguments();
        if (toolExecutions >= policy.maxToolExecutions()) {
            trace("RUN_FAILED", "Exceeded maximum number of tool executions: " + policy.maxToolExecutions());
            throw new IllegalStateException("Exceeded maximum number of tool executions: " + policy.maxToolExecutions());
        }


        // Check for timeout
        if ((timeSource.getAsLong() - startTime) > policy.timeout().toNanos()) {
            trace("RUN_FAILED", "Operation timed out");
            throw new IllegalStateException("Operation timed out");
        }
        toolExecutions++;
        var entry = lookupTool.lookup(args);
        trace("TOOL_EXECUTED", "Tool executed successfully.");
        var finalPayload = payloadBuilder.buildPayload(prompt, modelResponse.modelContent(), entry);
        if (modelRequests >= policy.maxModelRequests()) {
            trace("RUN_FAILED", "Exceeded maximum number of model requests: " + policy.maxModelRequests());
            throw new IllegalStateException("Exceeded maximum number of model requests: " + policy.maxModelRequests());
        }

        // Check for timeout
        if ((timeSource.getAsLong() - startTime) > policy.timeout().toNanos()) {
            trace("RUN_FAILED", "Operation timed out");
            throw new IllegalStateException("Operation timed out");
        }
        estimatedTokens += estimateTokens(finalPayload.toString());
        if (estimatedTokens > policy.maxEstimatedTokens()) {
            trace("RUN_FAILED", "Exceeded maximum estimated tokens: " + policy.maxEstimatedTokens());
            throw new IllegalStateException("Exceeded maximum estimated tokens: " + policy.maxEstimatedTokens());
        }
        modelRequests++;
        var finalReply = gateway.send(finalPayload);
        trace("MODEL_REQUEST_SENT", "Second Model request sent successfully.");
        estimatedTokens += estimateTokens(finalReply.toString());
        if (estimatedTokens > policy.maxEstimatedTokens()) {
            trace("RUN_FAILED", "Exceeded maximum estimated tokens: " + policy.maxEstimatedTokens());
            throw new IllegalStateException("Exceeded maximum estimated tokens: " + policy.maxEstimatedTokens());
        }
        var parts = finalReply.at("/candidates/0/content/parts");

        for (var part : parts) {
            if (part.has("functionCall")) {
                trace("RUN_FAILED", "The model requested another tool call after the one allowed lookup");
                throw new IllegalStateException("The model requested another tool call after the one allowed lookup");
            }
        }
        if (parts.size() == 0) {
            trace("RUN_FAILED", "The model response does not contain any content parts");
            throw new IllegalStateException("The model response does not contain any content parts");
        }
        var exerciseJsonText = parts.get(parts.size() - 1).path("text").textValue();
        if (exerciseJsonText == null || exerciseJsonText.isBlank()) {
            trace("RUN_FAILED", "The model response does not contain exercise JSON");
            throw new IllegalStateException("The model response does not contain exercise JSON");
        }

        try {
            Exercise exercise = mapper.readValue(exerciseJsonText, Exercise.class);
            List<String> validationErrors = validExercise(exercise, request.targetWord());
            if (validationErrors.isEmpty()) {
                trace("EXERCISE_ACCEPTED", "Exercise accepted successfully.");
                return exercise;
            } else {
                trace("RUN_FAILED", "The language model response does not conform to the expected Exercise schema: " + validationErrors);
                throw new IllegalStateException(
                        "The language model response does not conform to the expected Exercise schema: " + validationErrors);
            }
        } catch (JsonProcessingException exception) {
            trace("RUN_FAILED", "Failed to parse the language model response into an Exercise object");
            throw new IllegalStateException(
                    "Failed to parse the language model response into an Exercise object",
                    exception);
        }
    }

    private int estimateTokens(String json) {
        return (json.length() + 3) / 4;
    }

    private void trace(String event, String message) {
        System.out.println("[" + event + "] " + message);
    }
}