package io.github.virajgadhe.cachemorph.cache;

import java.util.Objects;

public record CacheEvent<K>(
        long sequence,
        Operation operation,
        K key,
        Outcome outcome) {

    public enum Operation {
        GET,
        PUT
    }

    public enum Outcome {
        HIT,
        MISS,
        INSERT,
        UPDATE
    }

    public CacheEvent {

        if (sequence <= 0) {
            throw new IllegalArgumentException(
                    "Event sequence must be positive");
        }

        Objects.requireNonNull(operation, "Operation cannot be null");
        Objects.requireNonNull(key, "Key cannot be null");
        Objects.requireNonNull(outcome, "Outcome cannot be null");

        boolean validOutcome = switch (operation) {
            case GET -> outcome == Outcome.HIT || outcome == Outcome.MISS;
            case PUT -> outcome == Outcome.INSERT || outcome == Outcome.UPDATE;
        };

        if (!validOutcome) {
            throw new IllegalArgumentException(
                    "Outcome does not match the operation");
        }
    }
}
