package dev.learning.vocabulary;

import com.fasterxml.jackson.databind.JsonNode;

@FunctionalInterface
public interface ToolCallingModelGateway {
    JsonNode send(JsonNode request);
}
