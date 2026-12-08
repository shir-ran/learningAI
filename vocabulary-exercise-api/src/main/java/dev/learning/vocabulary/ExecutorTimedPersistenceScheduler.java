package dev.learning.vocabulary;

import java.time.Duration;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

public final class ExecutorTimedPersistenceScheduler implements TimedPersistenceScheduler {
    private final ScheduledExecutorService executor = Executors.newSingleThreadScheduledExecutor(task -> {
        Thread thread = new Thread(task, "vocabulary-map-persistence");
        thread.setDaemon(true);
        return thread;
    });

    @Override
    public void scheduleAtFixedRate(Runnable task, Duration initialDelay, Duration period) {
        executor.scheduleAtFixedRate(
                task, initialDelay.toNanos(), period.toNanos(), TimeUnit.NANOSECONDS);
    }

    @Override
    public void close() {
        executor.shutdown();
    }
}
