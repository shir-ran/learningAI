package dev.learning.vocabulary;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ContextAwareTranslationMapTest {
    @TempDir
    Path temporaryDirectory;

    @Test
    void exactContextWinsAndSingleDifferentContextIsUsedAsFallback() {
        var map = new ContextAwareTranslationMap();
        var rivers = translation("bank", "bank of a river", "Rivers");
        var finance = translation("bank", "financial institution", "Finance");
        map.addWithoutReplacing(rivers);

        assertEquals(Optional.of(rivers), map.find(rivers.key(), "Rivers"));
        assertEquals(Optional.of(rivers), map.find(rivers.key(), "Travel"));

        map.addWithoutReplacing(finance);
        assertEquals(Optional.of(finance), map.find(finance.key(), "Finance"));
        assertTrue(map.find(finance.key(), "Travel").isEmpty());
        assertEquals(2, map.valuesFor(finance.key()).size());
    }

    @Test
    void addingSameContextDoesNotReplaceAndNewContextAppends() {
        var map = new ContextAwareTranslationMap();
        var original = translation("bank", "river edge", "Rivers");
        map.addWithoutReplacing(original);
        map.addWithoutReplacing(translation("bank", "new river meaning", "Rivers"));
        map.addWithoutReplacing(translation("bank", "financial institution", "Finance"));

        assertEquals(List.of(original, translation("bank", "financial institution", "Finance")),
                map.valuesFor(original.key()));
    }

    @Test
    void translationPersistenceRunsEverySixHoursAndNotOnInsert() {
        Path file = temporaryDirectory.resolve("translations.json");
        var scheduler = new FakeScheduler();
        var map = new ContextAwareTranslationMap(file, scheduler);
        var record = translation("station", "תחנה", "Travel");
        map.addWithoutReplacing(record);

        assertEquals(Duration.ofHours(6), scheduler.initialDelay);
        assertEquals(Duration.ofHours(6), scheduler.period);
        assertFalse(Files.exists(file), "An insert must only update memory.");

        scheduler.runScheduledTask();

        assertTrue(Files.exists(file));
        var reloaded = new ContextAwareTranslationMap(file, new FakeScheduler());
        assertEquals(Optional.of(record), reloaded.find(record.key(), "Travel"));
        map.close();
        assertTrue(scheduler.closed);
    }

    @Test
    void batchInsertDoesNotPersistUntilScheduledFlush() {
        Path file = temporaryDirectory.resolve("batch.json");
        var scheduler = new FakeScheduler();
        var map = new ContextAwareTranslationMap(file, scheduler);
        map.addBatchWithoutReplacing(List.of(
                translation("street", "רחוב", "Travel"),
                translation("ticket", "כרטיס", "Travel")));

        assertFalse(Files.exists(file));
        scheduler.runScheduledTask();
        assertTrue(Files.exists(file));
    }

    @Test
    void closeFlushesPendingEntriesAndClosesScheduler() {
        Path file = temporaryDirectory.resolve("shutdown.json");
        var scheduler = new FakeScheduler();
        var map = new ContextAwareTranslationMap(file, scheduler);
        var record = translation("platform", "רציף", "Travel");
        map.addWithoutReplacing(record);

        assertFalse(Files.exists(file), "Inserts should remain in memory until a flush.");
        map.close();

        assertTrue(Files.exists(file), "Closing the map should persist pending entries.");
        var reloaded = new ContextAwareTranslationMap(file, new FakeScheduler());
        assertEquals(Optional.of(record), reloaded.find(record.key(), "Travel"));
        assertTrue(scheduler.closed);
        map.close(); // Closing again must not cause an extra flush or fail.
    }

    @Test
    void scheduledPersistenceFailureDoesNotEscapeAndKeepsTheInMemoryValue() throws Exception {
        Path blocker = temporaryDirectory.resolve("not-a-directory");
        Files.writeString(blocker, "file");
        Path file = blocker.resolve("translations.json");
        var scheduler = new FakeScheduler();
        var map = new ContextAwareTranslationMap(file, scheduler);
        var record = translation("bridge", "גשר", "Travel");
        map.addWithoutReplacing(record);

        assertDoesNotThrow(scheduler::runScheduledTask);
        assertEquals(Optional.of(record), map.find(record.key(), "Travel"));
        assertFalse(Files.exists(file));
    }

    @Test
    void batchLookupSeparatesHitsAndMissesCorrectly() {
        var map = new ContextAwareTranslationMap();
        var street = translation("street", "רחוב", "Travel");
        var metro  = translation("metro",  "מטרו", "Travel");
        map.addWithoutReplacing(street);
        map.addWithoutReplacing(metro);

        ExerciseRequest request = new ExerciseRequest(
                "Hebrew", "English", "Travel",
                List.of("street", "taxi", "metro", "bus"),
                false, null, "B1", GameType.MATCHING_CARDS);

        VocabularyBatchLookupResult result = map.lookupBatch(request,
                List.of("street", "taxi", "metro", "bus"));

        assertEquals(List.of("street", "metro"),
                result.entries().stream().map(TranslationRecord::targetWord).toList());
        assertEquals(List.of("taxi", "bus"), result.missingTerms());
    }

    private static TranslationRecord translation(String word, String translation, String title) {
        return new TranslationRecord(word, translation, "Hebrew", "English", "B1", title);
    }

    private static final class FakeScheduler implements TimedPersistenceScheduler {
        private Runnable task;
        private Duration initialDelay;
        private Duration period;
        private boolean closed;

        @Override
        public void scheduleAtFixedRate(Runnable task, Duration initialDelay, Duration period) {
            this.task = task;
            this.initialDelay = initialDelay;
            this.period = period;
        }

        private void runScheduledTask() {
            task.run();
        }

        @Override
        public void close() {
            closed = true;
        }
    }
}
