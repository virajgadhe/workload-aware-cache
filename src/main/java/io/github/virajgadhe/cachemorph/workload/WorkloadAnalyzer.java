package io.github.virajgadhe.cachemorph.workload;

import io.github.virajgadhe.cachemorph.cache.CacheEvent;
import io.github.virajgadhe.cachemorph.cache.CacheEventListener;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

public final class WorkloadAnalyzer<K> implements CacheEventListener<K> {

    private final SlidingWindow<CacheEvent<K>> window;
    private final Map<K, Long> keyFrequencies;

    private long readCount;
    private long writeCount;
    private long hitCount;
    private long missCount;
    private long insertCount;
    private long updateCount;

    public WorkloadAnalyzer(int windowCapacity) {
        this.window = new SlidingWindow<>(windowCapacity);
        this.keyFrequencies = new HashMap<>();
    }

    public boolean isWindowFull() {
        return window.size() == window.capacity();
    }

    @Override
    public void onEvent(CacheEvent<K> event) {

        Objects.requireNonNull(event, "Event cannot be null");

        Optional<CacheEvent<K>> evictedEvent = window.add(event);

        if (evictedEvent.isPresent()) {
            removeContribution(evictedEvent.get());
        }

        addContribution(event);
    }

    public WorkloadProfile<K> getCurrentProfile() {

        return new WorkloadProfile<>(
                readCount + writeCount,
                readCount,
                writeCount,
                hitCount,
                missCount,
                insertCount,
                updateCount,
                keyFrequencies);
    }

    private void addContribution(CacheEvent<K> event) {

        switch (event.operation()) {
            case GET -> readCount++;
            case PUT -> writeCount++;
        }

        switch (event.outcome()) {
            case HIT -> hitCount++;
            case MISS -> missCount++;
            case INSERT -> insertCount++;
            case UPDATE -> updateCount++;
        }

        keyFrequencies.merge(event.key(), 1L, Long::sum);
    }

    private void removeContribution(CacheEvent<K> event) {

        switch (event.operation()) {
            case GET -> readCount = decrement(readCount, "Read count");
            case PUT -> writeCount = decrement(writeCount, "Write count");
        }

        switch (event.outcome()) {
            case HIT -> hitCount = decrement(hitCount, "HIT count");
            case MISS -> missCount = decrement(missCount, "MISS count");
            case INSERT -> insertCount = decrement(insertCount, "INSERT count");
            case UPDATE -> updateCount = decrement(updateCount, "UPDATE count");
        }

        decrementKeyFrequency(event.key());
    }

    private void decrementKeyFrequency(K key) {

        Long frequency = keyFrequencies.get(key);

        if (frequency == null) {
            throw new IllegalStateException(
                    "Evicted event refers to a key with no recorded frequency");
        }

        if (frequency == 1L) {
            keyFrequencies.remove(key);
        } else {
            keyFrequencies.put(key, frequency - 1);
        }
    }

    private static long decrement(long counter, String name) {

        if (counter <= 0) {
            throw new IllegalStateException(
                    name + " cannot become negative");
        }

        return counter - 1;
    }
}
