package dev.learning.vocabulary;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.List;
import java.util.Optional;

import static dev.learning.vocabulary.ExerciseValidator.validExercise;


public class VocabularyExerciseAgent {
    private final ToolCallingModelGateway gateway;
    private final VocabularyLookupTool lookupTool;

    private final ObjectMapper mapper = new ObjectMapper();

    private final GeminiToolResponsePayloadBuilder payloadBuilder;
    private final ExercisePromptBuilder promptBuilder;

    public VocabularyExerciseAgent(ToolCallingModelGateway gateway, VocabularyLookupTool lookupTool, GeminiToolResponsePayloadBuilder payloadBuilder, ExercisePromptBuilder promptBuilder) {
        this.gateway = gateway;
        this.lookupTool = lookupTool;
        this.payloadBuilder = payloadBuilder;
        this.promptBuilder = promptBuilder;
    }

    public Exercise generate(ExerciseRequest request) {
        String prompt = promptBuilder.build(request.nativeLanguage(), request.targetLanguage(), request.cefrLevel(), request.targetWord());
        var payload = mapper.createObjectNode();
        payload.putArray("contents").addObject().putArray("parts").addObject().put("text", prompt);
        var toolJsonNode = VocabularyLookupToolDefinitionLoader.load(mapper);
        payload.putArray("tools").addObject().putArray("functionDeclarations").add(toolJsonNode);

        var firstReply = gateway.send(payload);
        Optional<VocabularyToolRequest> toolRequest = VocabularyToolCallParser.parse(firstReply.toString());
        if (toolRequest.isEmpty()) {
            throw new IllegalStateException("Model response does not contain a tool request");
        }
        var modelResponse = toolRequest.get();
        var args = modelResponse.arguments();
        var entry = lookupTool.lookup(args);
        var finalPayload = payloadBuilder.buildPayload(prompt, modelResponse.modelContent(), entry);
        var finalReply = gateway.send(finalPayload);
        var parts = finalReply.at("/candidates/0/content/parts");

        for (var part : parts) {
            if (part.has("functionCall")) {
                throw new IllegalStateException("The model requested another tool call after the one allowed lookup");
            }
        }
        if (parts.size() == 0) {
            throw new IllegalStateException("The model response does not contain any content parts");
        }
        var exerciseJsonText = parts.get(parts.size() - 1).path("text").textValue();
        if (exerciseJsonText == null || exerciseJsonText.isBlank()) {
            throw new IllegalStateException("The model response does not contain exercise JSON");
        }

        try {
            Exercise exercise =  mapper.readValue(exerciseJsonText, Exercise.class);
            List<String> validationErrors = validExercise(exercise, request.targetWord());
            if (validationErrors.isEmpty()) {
                return exercise;
            } else {
                throw new IllegalStateException(
                        "The language model response does not conform to the expected Exercise schema: " + validationErrors);
            }
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException(
                    "Failed to parse the language model response into an Exercise object",
                    exception);
        }
    }
}
