package io.github.virajgadhe.cachemorph.cache;

import java.util.Objects;

/**
 * Records an actual eviction caused by an insertion request.
 */
public record CacheEvictionRecord<K, V>(
        long eventSequence,
        CacheEntrySnapshot<K, V> evictedEntry,
        K insertedKey,
        V insertedValue,
        ReplacementPolicyType activePolicy) {

    public CacheEvictionRecord {
        if (eventSequence <= 0) {
            throw new IllegalArgumentException(
                    "Event sequence must be positive");
        }

        Objects.requireNonNull(
                evictedEntry,
                "Evicted entry cannot be null");

        Objects.requireNonNull(
                insertedKey,
                "Inserted key cannot be null");

        Objects.requireNonNull(
                insertedValue,
                "Inserted value cannot be null");

        Objects.requireNonNull(
                activePolicy,
                "Active policy cannot be null");
    }
}
