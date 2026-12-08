package dev.learning.vocabulary;

import com.fasterxml.jackson.databind.JsonNode;

public record VocabularyBatchToolRequest(
        VocabularyBatchLookupArguments arguments,
        JsonNode modelContent,
        JsonNode functionCall) {
}
