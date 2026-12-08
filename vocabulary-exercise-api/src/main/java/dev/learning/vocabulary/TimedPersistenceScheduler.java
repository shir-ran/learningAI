package dev.learning.vocabulary;

import java.time.Duration;

public interface TimedPersistenceScheduler extends AutoCloseable {
    void scheduleAtFixedRate(Runnable task, Duration initialDelay, Duration period);

    @Override
    void close();
}
