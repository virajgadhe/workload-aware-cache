package io.github.virajgadhe.cachemorph.adaptive;

import io.github.virajgadhe.cachemorph.cache.CacheEntry;
import io.github.virajgadhe.cachemorph.cache.FifoPolicy;
import io.github.virajgadhe.cachemorph.cache.LruPolicy;
import io.github.virajgadhe.cachemorph.cache.ReplacementPolicy;
import io.github.virajgadhe.cachemorph.cache.ReplacementPolicyType;

import org.junit.jupiter.api.Test;

import java.util.Collection;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class AdaptiveCacheTest {

    @Test
    void switchesPolicyWhenWorkloadWindowBecomesFull() {

        AdaptiveCache<String, Integer> cache = new AdaptiveCache<>(
                1,
                4,
                new FifoPolicy<>(),
                new AdaptiveControllerConfig(0.20, 0.50, 1, 0.0, 0, 1));

        cache.put("A", 10);

        assertEquals(
                ReplacementPolicyType.FIFO,
                cache.getActivePolicyType());

        cache.put("A", 10);
        cache.put("A", 10);

        // The workload window is not full yet.
        assertEquals(
                ReplacementPolicyType.FIFO,
                cache.getActivePolicyType());

        // The fourth request completes the window and causes an eviction.
        cache.put("B", 20);

        assertEquals(
                ReplacementPolicyType.LFU,
                cache.getActivePolicyType());

        assertEquals(
                4,
                cache.getCurrentWorkloadProfile().getRequestCount());

        assertEquals(
                2,
                cache.getCurrentWorkloadProfile().getUniqueKeyCount());
    }

    @Test
    void preservesExistingEntriesAfterAdaptivePolicySwitch() {

        AdaptiveCache<String, Integer> cache = new AdaptiveCache<>(
                4,
                4,
                new FifoPolicy<>(),
                new AdaptiveControllerConfig(0.50, 0.50, 1, 0.0, 0, 0));

        cache.put("A", 10);
        cache.put("B", 20);
        cache.put("C", 30);
        cache.put("D", 40);

        // Change the access pattern to repeatedly access key A.
        cache.get("A");
        cache.get("A");
        cache.get("A");
        cache.get("A");

        assertEquals(
                ReplacementPolicyType.LFU,
                cache.getActivePolicyType());

        // Existing cache entries must survive the policy transition.
        assertEquals(10, cache.get("A").orElseThrow());
        assertEquals(20, cache.get("B").orElseThrow());
        assertEquals(30, cache.get("C").orElseThrow());
        assertEquals(40, cache.get("D").orElseThrow());
    }

    @Test
    void doesNotSwitchWithoutEvictionPressure() {

        AdaptiveCache<String, Integer> cache = new AdaptiveCache<>(
                4,
                4,
                new FifoPolicy<>(),
                new AdaptiveControllerConfig(0.20, 0.50, 1, 0.0, 0, 1));

        cache.put("A", 10);
        cache.put("A", 10);
        cache.put("A", 10);
        cache.put("A", 10);

        assertEquals(
                ReplacementPolicyType.FIFO,
                cache.getActivePolicyType());
    }

    @Test
    void evaluatesWorkloadAtReducedInterval() {

        AdaptiveCache<String, Integer> cache = new AdaptiveCache<>(
                8,
                8,
                new FifoPolicy<>(),
                new AdaptiveControllerConfig(0.50, 0.50, 3, 0.0, 0, 0),
                true);

        cache.put("A", 1);
        cache.put("B", 2);
        cache.put("C", 3);
        cache.put("D", 4);
        cache.put("E", 5);
        cache.put("F", 6);
        cache.put("G", 7);
        cache.put("H", 8);
        cache.get("A");
        cache.get("B");

        assertEquals(
                java.util.List.of(8L, 10L),
                cache.getWorkloadProfileHistory().stream()
                        .map(record -> record.eventSequence())
                        .toList());
    }

    @Test
    void exposesCacheSnapshotAndEvictionHistoryWhenTracingIsEnabled() {

        AdaptiveCache<String, Integer> cache = new AdaptiveCache<>(
                2,
                100,
                new FifoPolicy<>(),
                new AdaptiveControllerConfig(0.50, 0.50, 3),
                true);

        cache.put("A", 10);
        cache.put("B", 20);
        cache.get("A");
        cache.put("C", 30);

        assertEquals(
                java.util.List.of("B", "C"),
                cache.getCacheSnapshot().stream()
                        .map(snapshot -> snapshot.key())
                        .toList());

        assertEquals(1, cache.getEvictionHistory().size());

        var eviction = cache.getEvictionHistory().get(0);

        assertEquals(4, eviction.eventSequence());
        assertEquals("A", eviction.evictedEntry().key());
        assertEquals(10, eviction.evictedEntry().value());
        assertEquals("C", eviction.insertedKey());
        assertEquals(30, eviction.insertedValue());
        assertEquals(
                ReplacementPolicyType.FIFO,
                eviction.activePolicy());
    }

    @Test
    void detailedEvictionTracingRemainsDisabledByDefault() {

        AdaptiveCache<String, Integer> cache = new AdaptiveCache<>(
                1,
                100,
                new FifoPolicy<>(),
                new AdaptiveControllerConfig(0.50, 0.50, 3));

        cache.put("A", 10);
        cache.put("B", 20);

        assertEquals(1, cache.getPerformanceReport().getEvictionCount());
        assertEquals(1, cache.getCacheSnapshot().size());
        assertEquals("B", cache.getCacheSnapshot().get(0).key());
        assertEquals(0, cache.getEvictionHistory().size());
    }

    @Test
    void recordsProfileAndDecisionForEveryFullWindowEvaluation() {

        AdaptiveCache<String, Integer> cache = new AdaptiveCache<>(
                3,
                2,
                new FifoPolicy<>(),
                new AdaptiveControllerConfig(0.50, 0.50, 3),
                true);

        cache.put("A", 10);
        cache.put("B", 20);
        cache.get("A");

        var profiles = cache.getWorkloadProfileHistory();
        var decisions = cache.getAdaptiveDecisionHistory();

        assertEquals(2, profiles.size());
        assertEquals(2, decisions.size());

        assertEquals(2, profiles.get(0).eventSequence());
        assertEquals(3, profiles.get(1).eventSequence());

        assertEquals(2, profiles.get(0).profile().getRequestCount());
        assertEquals(2, profiles.get(1).profile().getRequestCount());

        assertEquals(2, decisions.get(0).eventSequence());
        assertEquals(3, decisions.get(1).eventSequence());

        assertThrows(
                UnsupportedOperationException.class,
                () -> profiles.clear());

        assertThrows(
                UnsupportedOperationException.class,
                () -> decisions.clear());
    }

    @Test
    void profileAndDecisionHistoryAreDisabledByDefault() {

        AdaptiveCache<String, Integer> cache = new AdaptiveCache<>(
                2,
                2,
                new FifoPolicy<>(),
                new AdaptiveControllerConfig(0.50, 0.50, 3));

        cache.put("A", 10);
        cache.put("B", 20);
        cache.get("A");

        assertEquals(0, cache.getWorkloadProfileHistory().size());
        assertEquals(0, cache.getAdaptiveDecisionHistory().size());
    }

    @Test
    void adaptiveSwitchFailureDoesNotFailCompletedCacheOperation() {

        AdaptiveCache<String, Integer> cache = new AdaptiveCache<>(
                2,
                1,
                new FifoPolicy<>(),
                new AdaptiveControllerConfig(0.50, 0.50, 1, 0.0, 0, 0),
                false,
                policyType -> switch (policyType) {
                    case FIFO -> new FifoPolicy<>();
                    case LRU -> new LruPolicy<>();
                    case LFU -> new FailingRebuildPolicy();
                });

        cache.put("A", 10);

        assertEquals(
                "A",
                cache.getCacheSnapshot().get(0).key());

        assertEquals(1, cache.getAdaptiveFailureCount());

        AdaptiveCache.AdaptiveFailure failure =
                cache.getLastAdaptiveFailure().orElseThrow();

        assertEquals(1, failure.eventSequence());
        assertEquals(
                "Simulated adaptive switch failure",
                failure.cause().getMessage());

        assertEquals(
                ReplacementPolicyType.FIFO,
                cache.getActivePolicyType());

        assertEquals(
                0,
                cache.getPerformanceReport().getSuccessfulSwitchCount());

        assertEquals(
                1,
                cache.getPerformanceReport().getFailedSwitchCount());

        assertEquals(1, cache.getPerformanceReport().getRequestCount());
        assertEquals(0, cache.getPerformanceReport().getHitCount());
        assertEquals(0, cache.getPerformanceReport().getMissCount());

        assertEquals(10, cache.get("A").orElseThrow());
    }

    private static final class FailingRebuildPolicy
            implements ReplacementPolicy<String, Integer> {

        @Override
        public void onInsert(CacheEntry<String, Integer> entry) {
        }

        @Override
        public void onAccess(CacheEntry<String, Integer> entry) {
        }

        @Override
        public void onRemove(CacheEntry<String, Integer> entry) {
        }

        @Override
        public Optional<CacheEntry<String, Integer>> selectVictim() {
            return Optional.empty();
        }

        @Override
        public void rebuild(Collection<CacheEntry<String, Integer>> entries) {
            throw new IllegalStateException(
                    "Simulated adaptive switch failure");
        }

        @Override
        public ReplacementPolicyType getType() {
            return ReplacementPolicyType.LFU;
        }
    }
}
