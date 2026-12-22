package dev.learning.vocabulary;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.net.URI;
import java.nio.file.Path;
import javax.net.ssl.HttpsURLConnection;
import java.time.Duration;
import java.util.List;

public final class VocabularyLabApplication {
    private VocabularyLabApplication() {}

    public static void main(String[] args) {
        System.out.println("Vocabulary Lab is starting...");

        String apiKey = System.getenv("GOOGLE_API_KEY");
        if (apiKey == null || apiKey.isBlank()) {
            throw new IllegalStateException(
                    "GOOGLE_API_KEY is missing from the IntelliJ Run Configuration");
        }
        verifyGoogleConnectivity();

        String model = System.getenv().getOrDefault("GEMINI_MODEL", "gemini-3.1-flash-lite");

        ObjectMapper objectMapper = new ObjectMapper();
        ToolCallingModelGateway gateway =
                new GeminiRestToolCallingModelGateway(apiKey, model);
        System.out.println("Gemini backend = Gemini Developer API (direct REST)");
        System.out.println("Gemini model = " + model);
        String exerciseTitle = args.length == 0 ? "Travel around a city" : String.join(" ", args);
        var request = new ExerciseRequest(
                "Hebrew",
                "English",
                exerciseTitle,
                List.of("street", "station", "ticket"),
                true,
                8,
                "B1",
                GameType.VOCABULARY_QUIZ);
        AgentRunPolicy policy = new AgentRunPolicy(2, 1, Duration.ofSeconds(30), 4_000);
        ContextAwareTranslationMap vocabulary = new ContextAwareTranslationMap(
                Path.of("data", "vocabulary-translations.json"));
        Thread shutdownHook = new Thread(vocabulary::close, "vocabulary-map-shutdown-flush");
        Runtime.getRuntime().addShutdownHook(shutdownHook);
        VocabularyGameCreator creator = new VocabularyGameCreator(
                gateway, vocabulary, policy, System::nanoTime);

        System.out.printf("Creating a %s game about '%s'...%n",
                request.gameType().jsonName(), request.exerciseTitle());
        long startedAt = System.nanoTime();

        try {
            JsonNode game = creator.create(request);
            long elapsedMillis = (System.nanoTime() - startedAt) / 1_000_000;
            System.out.printf("Gemini responded in %d ms.%n%n", elapsedMillis);
            System.out.println(objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(game));
        } catch (VocabularyGameCreationException exception) {
            long elapsedMillis = (System.nanoTime() - startedAt) / 1_000_000;
            System.err.printf("Game creation failed after %d ms: %s%n",
                    elapsedMillis, exception.getMessage());
            System.err.println("[GAME_CREATION_DIAGNOSTIC] Full exception details follow:");
            exception.printStackTrace(System.err);
        } catch (Exception exception) {
            throw new IllegalStateException("Could not print the created game JSON.", exception);
        } finally {
            try {
                vocabulary.close();
            } catch (IllegalStateException shutdownAlreadyStarted) {
                System.err.println("[PERSISTENCE_FAILED] Shutdown flush failed: "
                        + shutdownAlreadyStarted.getMessage());
                shutdownAlreadyStarted.printStackTrace(System.err);
            }
            try {
                Runtime.getRuntime().removeShutdownHook(shutdownHook);
            } catch (IllegalStateException shutdownAlreadyStarted) {
                // JVM shutdown already runs the idempotent hook.
            }
        }
    }

    private static void verifyGoogleConnectivity() {
        try {
            HttpsURLConnection connection = (HttpsURLConnection) URI
                    .create("https://generativelanguage.googleapis.com/")
                    .toURL()
                    .openConnection();
            connection.setConnectTimeout(10_000);
            connection.setReadTimeout(15_000);
            connection.connect();
            System.out.println("Java HTTPS preflight status = " + connection.getResponseCode());
            connection.disconnect();
        } catch (Exception exception) {
            System.err.println("Java HTTPS preflight failed: "
                    + exception.getClass().getSimpleName()
                    + ": "
                    + exception.getMessage());
            exception.printStackTrace(System.err);
        }
    }
}

