package io.github.virajgadhe.cachemorph.cache;

import java.util.Objects;

/**
 * Immutable copy of a cache entry's metadata.
 *
 * The value is a reference to the stored value. For stable snapshot contents,
 * callers should use immutable value objects, such as Product.
 */
public record CacheEntrySnapshot<K, V>(
        K key,
        V value,
        long accessCount,
        long insertionOrder,
        long lastAccessOrder) {

    public CacheEntrySnapshot {
        Objects.requireNonNull(key, "Key cannot be null");
        Objects.requireNonNull(value, "Value cannot be null");

        if (accessCount <= 0) {
            throw new IllegalArgumentException(
                    "Access count must be positive");
        }

        if (insertionOrder <= 0) {
            throw new IllegalArgumentException(
                    "Insertion order must be positive");
        }

        if (lastAccessOrder < insertionOrder) {
            throw new IllegalArgumentException(
                    "Last access order cannot precede insertion order");
        }
    }
}
