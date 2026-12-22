package dev.learning.vocabulary;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * In-memory translation storage. A key may retain multiple context-tagged
 * translations; adding a new context never replaces existing values.
 */
public final class ContextAwareTranslationMap implements AutoCloseable, TranslationStore {
    private static final java.time.Duration PERSISTENCE_INTERVAL = java.time.Duration.ofHours(6);
    private final Map<TranslationKey, List<TranslationRecord>> entries = new HashMap<>(); // In the future would use hazelcast to make the same source available for multiple replicates.
    private final ObjectMapper mapper = new ObjectMapper();
    private final Path persistenceFile; // In the future would use AWS or GCP to persist the data in a more robust way.
    private final TimedPersistenceScheduler persistenceScheduler;
    private boolean closed;

    public ContextAwareTranslationMap() {
        this.persistenceFile = null;
        this.persistenceScheduler = null;
    }

    public ContextAwareTranslationMap(Path persistenceFile) {
        this(persistenceFile, new ExecutorTimedPersistenceScheduler());
    }

    public ContextAwareTranslationMap(Path persistenceFile, TimedPersistenceScheduler persistenceScheduler) {
        this.persistenceFile = Objects.requireNonNull(persistenceFile, "persistenceFile is required");
        this.persistenceScheduler = Objects.requireNonNull(
                persistenceScheduler, "persistenceScheduler is required");
        loadExistingEntries();
        this.persistenceScheduler.scheduleAtFixedRate(
                this::persistScheduledEntries, PERSISTENCE_INTERVAL, PERSISTENCE_INTERVAL);
    }

    public synchronized Optional<TranslationRecord> find(
            TranslationKey key,
            String exerciseTitle) {
        Objects.requireNonNull(key, "key is required");
        Objects.requireNonNull(exerciseTitle, "exerciseTitle is required");

        List<TranslationRecord> values = entries.get(key);
        if (values == null || values.isEmpty()) {
            return Optional.empty();
        }

        for (TranslationRecord value : values) {
            if (value.exerciseTitle().equals(exerciseTitle)) {
                return Optional.of(value);
            }
        }
        return values.size() == 1 ? Optional.of(values.getFirst()) : Optional.empty();
    }

    /**
     * Adds a translation for a new context without replacing existing values.
     * If that exact key/context pair already exists, it is left unchanged.
     */
    public synchronized void addWithoutReplacing(TranslationRecord record) {
        Objects.requireNonNull(record, "record is required");
        List<TranslationRecord> values = entries.computeIfAbsent(
                record.key(), ignored -> new ArrayList<>());
        boolean contextAlreadyStored = values.stream()
                .anyMatch(value -> value.exerciseTitle().equals(record.exerciseTitle()));
        if (!contextAlreadyStored) {
            values.add(record);
        }
    }

    public synchronized List<TranslationRecord> valuesFor(TranslationKey key) {
        Objects.requireNonNull(key, "key is required");
        return List.copyOf(entries.getOrDefault(key, List.of()));
    }

    public synchronized VocabularyBatchLookupResult lookupBatch(
            ExerciseRequest request,
            List<String> terms) {
        Objects.requireNonNull(request, "request is required");
        Objects.requireNonNull(terms, "terms are required");
        List<TranslationRecord> found = new ArrayList<>();
        List<String> missing = new ArrayList<>();
        for (String term : terms) {
            TranslationKey key = new TranslationKey(
                    term, request.sourceLanguage(), request.targetLanguage(), request.cefrLevel());
            find(key, request.exerciseTitle()).ifPresentOrElse(found::add, () -> missing.add(term));
        }
        return new VocabularyBatchLookupResult(found, missing);
    }

    public synchronized void addBatchWithoutReplacing(List<TranslationRecord> records) {
        Objects.requireNonNull(records, "records are required");
        for (TranslationRecord record : records) {
            Objects.requireNonNull(record, "record is required");
            List<TranslationRecord> values = entries.computeIfAbsent(
                    record.key(), ignored -> new ArrayList<>());
            boolean contextAlreadyStored = values.stream()
                    .anyMatch(value -> value.exerciseTitle().equals(record.exerciseTitle()));
            if (!contextAlreadyStored) {
                values.add(record);
            }
        }
        // Persistence is intentionally deferred to the scheduled six-hour flush.
    }

    private void loadExistingEntries() {
        if (!Files.exists(persistenceFile)) {
            return;
        }
        try {
            List<TranslationRecord> records = mapper.readValue(
                    persistenceFile.toFile(), new TypeReference<>() {});
            for (TranslationRecord record : records) {
                entries.computeIfAbsent(record.key(), ignored -> new ArrayList<>()).add(record);
            }
        } catch (IOException | RuntimeException exception) {
            throw new IllegalStateException("Could not load the local vocabulary translations.", exception);
        }
    }

    private synchronized void persistEntries() {
        if (persistenceFile == null) {
            return;
        }
        Path parent = persistenceFile.toAbsolutePath().getParent();
        Path temporary = persistenceFile.resolveSibling(persistenceFile.getFileName() + ".tmp");
        try {
            if (parent != null) {
                Files.createDirectories(parent);
            }
            List<TranslationRecord> records = entries.values().stream()
                    .flatMap(List::stream)
                    .toList();
            mapper.writerWithDefaultPrettyPrinter().writeValue(temporary.toFile(), records);
            try {
                Files.move(temporary, persistenceFile,
                        StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException exception) {
                Files.move(temporary, persistenceFile, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException exception) {
            try {
                Files.deleteIfExists(temporary);
            } catch (IOException ignored) {
                // Keep the original persistence failure as the reported cause.
            }
            throw new IllegalStateException("Could not persist local vocabulary translations.", exception);
        }
    }

    private void persistScheduledEntries() {
        try {
            persistEntries();
        } catch (RuntimeException exception) {
            System.err.println("[PERSISTENCE_FAILED] Could not persist local vocabulary translations: "
                    + exception.getClass().getSimpleName());
        }
    }

    @Override
    public synchronized void close() {
        if (closed) {
            return;
        }
        closed = true;
        if (persistenceScheduler == null) {
            return;
        }
        try {
            // Keep inserts cheap during the run, but do not lose them on a normal shutdown.
            persistEntries();
        } finally {
            persistenceScheduler.close();
        }
    }
}
