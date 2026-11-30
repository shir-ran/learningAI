package dev.learning.vocabulary;

import com.fasterxml.jackson.databind.JsonNode;

public record VocabularyToolRequest(
        VocabularyLookupArguments arguments,
        JsonNode modelContent) {
}
