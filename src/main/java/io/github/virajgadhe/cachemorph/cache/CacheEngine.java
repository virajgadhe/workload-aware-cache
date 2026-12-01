package io.github.virajgadhe.cachemorph.cache;

import io.github.virajgadhe.cachemorph.performance.PerformanceMetricsListener;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

public final class CacheEngine<K, V> {

    private final int capacity;
    private final Map<K, CacheEntry<K, V>> storage;

    private final CacheEventListener<K> eventListener;
    private final PerformanceMetricsListener performanceMetricsListener;

    private ReplacementPolicy<K, V> replacementPolicy;

    private long operationOrder;
    private long eventSequence;
    private long hitCount;
    private long missCount;
    private long evictionCount;

    private final boolean detailedTracingEnabled;
    private final List<CacheEvictionRecord<K, V>> evictionHistory;

    public CacheEngine(
            int capacity,
            ReplacementPolicy<K, V> replacementPolicy) {

        this(
                capacity,
                replacementPolicy,
                event -> {
                },
                PerformanceMetricsListener.NO_OP);
    }

    public CacheEngine(
            int capacity,
            ReplacementPolicy<K, V> replacementPolicy,
            CacheEventListener<K> eventListener) {

        this(
                capacity,
                replacementPolicy,
                eventListener,
                PerformanceMetricsListener.NO_OP);
    }

    public CacheEngine(
            int capacity,
            ReplacementPolicy<K, V> replacementPolicy,
            CacheEventListener<K> eventListener,
            PerformanceMetricsListener performanceMetricsListener) {

        this(
                capacity,
                replacementPolicy,
                eventListener,
                performanceMetricsListener,
                false);
    }

    public CacheEngine(
            int capacity,
            ReplacementPolicy<K, V> replacementPolicy,
            CacheEventListener<K> eventListener,
            PerformanceMetricsListener performanceMetricsListener,
            boolean detailedTracingEnabled) {

        if (capacity <= 0) {
            throw new IllegalArgumentException(
                    "Cache capacity must be greater than zero");
        }

        this.capacity = capacity;
        this.storage = new HashMap<>();
        this.detailedTracingEnabled = detailedTracingEnabled;
        this.evictionHistory = detailedTracingEnabled
                ? new ArrayList<>()
                : List.of();

        this.replacementPolicy = Objects.requireNonNull(
                replacementPolicy,
                "Replacement policy cannot be null");

        this.eventListener = Objects.requireNonNull(
                eventListener,
                "Event listener cannot be null");

        this.performanceMetricsListener = Objects.requireNonNull(
                performanceMetricsListener,
                "Performance metrics listener cannot be null");

        // A new cache starts empty, so its policy must start empty too.
        this.replacementPolicy.rebuild(List.of());
    }

    public ReplacementPolicyType getActivePolicyType() {
        return replacementPolicy.getType();
    }

    public void put(K key, V value) {

        Objects.requireNonNull(key, "Key cannot be null");
        Objects.requireNonNull(value, "Value cannot be null");

        long startNanos = System.nanoTime();

        CacheEntry<K, V> existingEntry = storage.get(key);

        // Update an existing entry.
        if (existingEntry != null) {

            existingEntry.updateValue(value);
            existingEntry.recordAccess(++operationOrder);

            replacementPolicy.onAccess(existingEntry);

            publishEventAndPerformanceMetrics(
                    CacheEvent.Operation.PUT,
                    key,
                    CacheEvent.Outcome.UPDATE,
                    startNanos);

            return;
        }

        // Evict an entry when the cache reaches capacity.
        if (storage.size() >= capacity) {

            CacheEntry<K, V> victim = replacementPolicy
                    .selectVictim()
                    .orElseThrow(() -> new IllegalStateException(
                            "No eviction candidate available"));

            CacheEntry<K, V> storedEntry = storage.get(victim.getKey());

            if (storedEntry != victim) {
                throw new IllegalStateException(
                        "Replacement policy returned an invalid entry");
            }

            CacheEntrySnapshot<K, V> evictedSnapshot = null;
            ReplacementPolicyType evictionPolicy = null;

            if (detailedTracingEnabled) {
                evictedSnapshot = snapshotOf(victim);
                evictionPolicy = replacementPolicy.getType();
            }

            replacementPolicy.onRemove(victim);
            storage.remove(victim.getKey());

            evictionCount++;

            if (detailedTracingEnabled) {
                evictionHistory.add(new CacheEvictionRecord<>(
                        eventSequence + 1,
                        evictedSnapshot,
                        key,
                        value,
                        evictionPolicy));
            }
        }

        // Create and store the new entry.
        long insertionOrder = ++operationOrder;

        CacheEntry<K, V> newEntry = new CacheEntry<>(
                key,
                value,
                insertionOrder,
                insertionOrder,
                1);

        replacementPolicy.onInsert(newEntry);

        try {
            storage.put(key, newEntry);
        } catch (RuntimeException failure) {

            try {
                replacementPolicy.onRemove(newEntry);
            } catch (RuntimeException rollbackFailure) {
                failure.addSuppressed(rollbackFailure);
            }

            throw failure;
        }

        publishEventAndPerformanceMetrics(
                CacheEvent.Operation.PUT,
                key,
                CacheEvent.Outcome.INSERT,
                startNanos);
    }

    public Optional<V> get(K key) {

        Objects.requireNonNull(key, "Key cannot be null");

        long startNanos = System.nanoTime();

        CacheEntry<K, V> entry = storage.get(key);

        if (entry == null) {

            missCount++;

            publishEventAndPerformanceMetrics(
                    CacheEvent.Operation.GET,
                    key,
                    CacheEvent.Outcome.MISS,
                    startNanos);

            return Optional.empty();
        }

        hitCount++;

        entry.recordAccess(++operationOrder);
        replacementPolicy.onAccess(entry);

        publishEventAndPerformanceMetrics(
                CacheEvent.Operation.GET,
                key,
                CacheEvent.Outcome.HIT,
                startNanos);

        return Optional.of(entry.getValue());
    }

    /**
     * Returns an immutable snapshot ordered by insertion order.
     * Snapshot creation happens only when requested.
     */
    public List<CacheEntrySnapshot<K, V>> getCacheSnapshot() {

        List<CacheEntrySnapshot<K, V>> snapshot =
                new ArrayList<>(storage.size());

        for (CacheEntry<K, V> entry : storage.values()) {
            snapshot.add(snapshotOf(entry));
        }

        snapshot.sort(
                (first, second) -> Long.compare(
                        first.insertionOrder(),
                        second.insertionOrder()));

        return List.copyOf(snapshot);
    }

    /**
     * Returns the recorded eviction history.
     * The result is empty when detailed tracing is disabled.
     */
    public List<CacheEvictionRecord<K, V>> getEvictionHistory() {
        return List.copyOf(evictionHistory);
    }

    private CacheEntrySnapshot<K, V> snapshotOf(CacheEntry<K, V> entry) {
        return new CacheEntrySnapshot<>(
                entry.getKey(),
                entry.getValue(),
                entry.getAccessCount(),
                entry.getInsertionOrder(),
                entry.getLastAccessOrder());
    }

    public boolean containsKey(K key) {

        Objects.requireNonNull(key, "Key cannot be null");

        return storage.containsKey(key);
    }

    public int size() {
        return storage.size();
    }

    public int capacity() {
        return capacity;
    }

    public long getHitCount() {
        return hitCount;
    }

    public long getMissCount() {
        return missCount;
    }

    public long getEvictionCount() {
        return evictionCount;
    }

    public double getHitRatio() {

        long totalRequests = hitCount + missCount;

        if (totalRequests == 0) {
            return 0.0;
        }

        return (double) hitCount / totalRequests;
    }

    public void switchPolicy(ReplacementPolicy<K, V> newPolicy) {

        Objects.requireNonNull(
                newPolicy,
                "Replacement policy cannot be null");

        // No work is required if the policy is already active.
        if (newPolicy == replacementPolicy) {
            return;
        }

        ReplacementPolicyType previousPolicyType = replacementPolicy.getType();

        ReplacementPolicyType newPolicyType = newPolicy.getType();

        long startNanos = System.nanoTime();

        try {

            // Give the new policy a snapshot of existing cache entries.
            newPolicy.rebuild(new ArrayList<>(storage.values()));

        } catch (RuntimeException exception) {

            long durationNanos = System.nanoTime() - startNanos;

            try {
                performanceMetricsListener.onPolicySwitchFailed(
                        previousPolicyType,
                        newPolicyType,
                        durationNanos);

            } catch (RuntimeException | Error metricsException) {

                // Preserve the original policy-switch failure.
                if (metricsException != exception) {
                    exception.addSuppressed(metricsException);
                }
            }

            throw exception;
        }

        // Activate the policy after successful reconstruction.
        this.replacementPolicy = newPolicy;

        long durationNanos = System.nanoTime() - startNanos;

        performanceMetricsListener.onPolicySwitchCompleted(
                previousPolicyType,
                newPolicyType,
                durationNanos);
    }

    private void publishEventAndPerformanceMetrics(
            CacheEvent.Operation operation,
            K key,
            CacheEvent.Outcome outcome,
            long startNanos) {

        CacheEvent<K> event = new CacheEvent<>(
                ++eventSequence,
                operation,
                key,
                outcome);

        Throwable eventFailure = null;

        try {
            eventListener.onEvent(event);
        } catch (RuntimeException | Error exception) {
            eventFailure = exception;
        }

        try {
            publishPerformanceMetrics(event, startNanos);
        } catch (RuntimeException | Error metricsException) {

            if (eventFailure == null) {
                throw metricsException;
            }

            // Preserve the original event-listener failure.
            if (metricsException != eventFailure) {
                eventFailure.addSuppressed(metricsException);
            }
        }

        if (eventFailure instanceof RuntimeException exception) {
            throw exception;
        }

        if (eventFailure instanceof Error error) {
            throw error;
        }
    }

    private void publishPerformanceMetrics(
            CacheEvent<K> event,
            long startNanos) {

        long durationNanos = System.nanoTime() - startNanos;

        performanceMetricsListener.onRequestCompleted(
                event,
                durationNanos,
                evictionCount);
    }
}
