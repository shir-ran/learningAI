package dev.learning.vocabulary;

import com.fasterxml.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public final class VocabularyBatchToolCallParser {
    private static final String TOOL_NAME = "lookup_vocabulary_entries";

    private VocabularyBatchToolCallParser() {
    }

    public static VocabularyBatchToolRequest parse(JsonNode reply, ExerciseRequest request) {
        JsonNode content = reply.path("candidates").path(0).path("content");
        JsonNode parts = content.path("parts");
        if (!parts.isArray()) {
            throw new IllegalArgumentException("The model response has no content parts.");
        }

        JsonNode found = null;
        for (JsonNode part : parts) {
            if (part.has("functionCall")) {
                if (found != null) {
                    throw new IllegalArgumentException("Only one batch lookup call is allowed.");
                }
                found = part.get("functionCall");
            }
        }
        if (found == null) {
            throw new IllegalArgumentException("The model did not request the vocabulary batch lookup.");
        }
        if (!TOOL_NAME.equals(found.path("name").asText())) {
            throw new IllegalArgumentException("Unexpected model tool request.");
        }

        JsonNode argsNode = found.path("args");
        if (!argsNode.isObject() || argsNode.size() != 1 || !argsNode.has("terms")) {
            throw new IllegalArgumentException("The batch lookup must contain only a 'terms' argument.");
        }
        JsonNode termsNode = argsNode.path("terms");
        if (!termsNode.isArray()) {
            throw new IllegalArgumentException("The 'terms' argument must be an array.");
        }

        List<String> terms = new ArrayList<>();
        Set<String> normalized = new HashSet<>();
        for (JsonNode termNode : termsNode) {
            if (!termNode.isTextual() || termNode.asText().isBlank()) {
                throw new IllegalArgumentException("Every lookup term must be a nonblank string.");
            }
            String term = termNode.asText().strip();
            if (!normalized.add(term.toLowerCase(Locale.ROOT))) {
                throw new IllegalArgumentException("The batch lookup terms must be unique.");
            }
            terms.add(term);
        }

        int expectedCount = request.desiredTotalWordCount();
        if (terms.size() != expectedCount) {
            throw new IllegalArgumentException("The model must request lookup for exactly the desired total number of terms.");
        }
        Set<String> requestedSeeds = new HashSet<>();
        request.words().forEach(word -> requestedSeeds.add(word.strip().toLowerCase(Locale.ROOT)));
        if (!normalized.containsAll(requestedSeeds)) {
            throw new IllegalArgumentException("The model's completed list must retain every creator-provided example.");
        }
        return new VocabularyBatchToolRequest(
                new VocabularyBatchLookupArguments(terms), content.deepCopy(), found.deepCopy());
    }
}
