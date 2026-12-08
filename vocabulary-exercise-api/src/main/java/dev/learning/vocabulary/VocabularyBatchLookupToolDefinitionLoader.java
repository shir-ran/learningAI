package dev.learning.vocabulary;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.io.InputStream;
import java.util.Objects;

public final class VocabularyBatchLookupToolDefinitionLoader {
    private VocabularyBatchLookupToolDefinitionLoader() {
    }

    public static JsonNode load(ObjectMapper mapper) {
        InputStream input = VocabularyBatchLookupToolDefinitionLoader.class
                .getResourceAsStream("/vocabulary-batch-lookup-tool.json");
        Objects.requireNonNull(input, "vocabulary-batch-lookup-tool.json was not found");
        try (input) {
            return mapper.readTree(input);
        } catch (IOException exception) {
            throw new IllegalStateException("Could not read vocabulary-batch-lookup-tool.json", exception);
        }
    }
}
