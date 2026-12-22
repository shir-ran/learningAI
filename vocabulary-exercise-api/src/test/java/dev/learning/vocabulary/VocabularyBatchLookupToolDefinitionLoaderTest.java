package dev.learning.vocabulary;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class VocabularyBatchLookupToolDefinitionLoaderTest {
    @Test
    void declaresBatchLookupUsingGeminiCompatibleFunctionSchema() {
        var definition = VocabularyBatchLookupToolDefinitionLoader.load(new ObjectMapper());
        var parameters = definition.path("parameters");
        var terms = parameters.path("properties").path("terms");

        assertEquals("lookup_vocabulary_entries", definition.path("name").asText());
        assertEquals("object", parameters.path("type").asText());
        assertFalse(parameters.has("additionalProperties"),
                "Gemini's FunctionDeclaration Schema does not accept additionalProperties.");
        assertEquals("array", terms.path("type").asText());
        assertEquals(8, terms.path("minItems").asInt());
        assertEquals(20, terms.path("maxItems").asInt());
        assertEquals("terms", parameters.path("required").path(0).asText());
    }
}
