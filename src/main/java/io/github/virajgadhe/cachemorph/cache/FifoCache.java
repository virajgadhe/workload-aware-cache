package io.github.virajgadhe.cachemorph.cache;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

public final class FifoCache<K, V> {

    private final int capacity;
    private final Map<K, V> cache;
    private final Deque<K> insertionOrder;

    public FifoCache(int capacity) {

        if (capacity <= 0) {
            throw new IllegalArgumentException(
                    "Cache capacity must be greater than zero"
            );
        }

        this.capacity = capacity;
        this.cache = new HashMap<>();
        this.insertionOrder = new ArrayDeque<>();
    }

    public void put(K key, V value) {

        Objects.requireNonNull(key, "Key cannot be null");
        Objects.requireNonNull(value, "Value cannot be null");

        // Update an existing entry without changing its FIFO position.
        if (cache.containsKey(key)) {
            cache.put(key, value);
            return;
        }

        // Remove the oldest entry when the cache is full.
        if (cache.size() == capacity) {
            K oldestKey = insertionOrder.removeFirst();
            cache.remove(oldestKey);
        }

        cache.put(key, value);
        insertionOrder.addLast(key);
    }

    public Optional<V> get(K key) {

        Objects.requireNonNull(key, "Key cannot be null");

        return Optional.ofNullable(cache.get(key));
    }

    public boolean containsKey(K key) {

        Objects.requireNonNull(key, "Key cannot be null");

        return cache.containsKey(key);
    }

    public int size() {
        return cache.size();
    }

    public int capacity() {
        return capacity;
    }
}
