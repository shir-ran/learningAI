package dev.learning.vocabulary;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

public final class VocabularyBatchToolResponsePayloadBuilder {
    private final ObjectMapper mapper;

    public VocabularyBatchToolResponsePayloadBuilder(ObjectMapper mapper) {
        this.mapper = mapper;
    }

    public ObjectNode build(String prompt, JsonNode modelContent, JsonNode functionCall,
                            VocabularyBatchLookupResult result) {
        ObjectNode payload = mapper.createObjectNode();
        var contents = payload.putArray("contents");
        contents.addObject().put("role", "user")
                .putArray("parts").addObject().put("text", prompt);
        contents.add(modelContent.deepCopy());

        ObjectNode response = contents.addObject().put("role", "user")
                .putArray("parts").addObject().putObject("functionResponse");
        response.put("name", functionCall.path("name").asText());
        JsonNode callId = functionCall.path("id");
        if (callId.isTextual()) {
            response.put("id", callId.asText());
        }
        response.set("response", mapper.valueToTree(result));
        return payload;
    }
}
