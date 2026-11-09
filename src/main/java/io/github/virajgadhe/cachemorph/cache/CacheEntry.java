package io.github.virajgadhe.cachemorph.cache;

import java.util.Objects;

public final class CacheEntry<K, V> {

    private final K key;
    private V value;

    private final long insertionOrder;
    private long lastAccessOrder;
    private long accessCount;

    CacheEntry(
            K key,
            V value,
            long insertionOrder,
            long lastAccessOrder,
            long accessCount
    ) {
        this.key = Objects.requireNonNull(key, "Key cannot be null");
        this.value = Objects.requireNonNull(value, "Value cannot be null");

        if (insertionOrder <= 0) {
            throw new IllegalArgumentException(
                    "Insertion order must be positive"
            );
        }

        if (lastAccessOrder < insertionOrder) {
            throw new IllegalArgumentException(
                    "Last access order cannot precede insertion order"
            );
        }

        if (accessCount <= 0) {
            throw new IllegalArgumentException(
                    "Access count must be positive"
            );
        }

        this.insertionOrder = insertionOrder;
        this.lastAccessOrder = lastAccessOrder;
        this.accessCount = accessCount;
    }

    public K getKey() {
        return key;
    }

    public V getValue() {
        return value;
    }

    public long getInsertionOrder() {
        return insertionOrder;
    }

    public long getLastAccessOrder() {
        return lastAccessOrder;
    }

    public long getAccessCount() {
        return accessCount;
    }

    void updateValue(V value) {
        this.value = Objects.requireNonNull(value, "Value cannot be null");
    }

    void recordAccess(long accessOrder) {
        if (accessOrder <= lastAccessOrder) {
            throw new IllegalArgumentException(
                    "Access order must be greater than the previous access order"
            );
        }

        this.lastAccessOrder = accessOrder;
        this.accessCount++;
    }
}
