package dev.learning.vocabulary;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Objects;

/** Direct REST adapter for the tool-calling model boundary. */
public final class GeminiRestToolCallingModelGateway implements ToolCallingModelGateway {
    private static final String BASE_URL =
            "https://generativelanguage.googleapis.com/v1beta/models/";

    private final HttpClient client;
    private final ObjectMapper mapper;
    private final String apiKey;
    private final String model;

    public GeminiRestToolCallingModelGateway(String apiKey, String model) {
        this.apiKey = Objects.requireNonNull(apiKey, "apiKey is required");
        this.model = Objects.requireNonNull(model, "model is required");
        this.client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .build();
        this.mapper = new ObjectMapper();
    }

    @Override
    public JsonNode send(JsonNode requestPayload) {
        try {
            HttpRequest request = HttpRequest.newBuilder(
                            URI.create(BASE_URL + model + ":generateContent"))
                    .timeout(Duration.ofSeconds(20))
                    .header("Content-Type", "application/json")
                    .header("x-goog-api-key", apiKey)
                    .POST(HttpRequest.BodyPublishers.ofString(mapper.writeValueAsString(requestPayload)))
                    .build();
            HttpResponse<String> response = client.send(
                    request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                throw new IllegalStateException("Gemini returned HTTP " + response.statusCode()
                        + ": " + response.body());
            }
            return mapper.readTree(response.body());
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Gemini request was interrupted", exception);
        } catch (IOException exception) {
            throw new IllegalStateException("Gemini request failed", exception);
        }
    }
}
