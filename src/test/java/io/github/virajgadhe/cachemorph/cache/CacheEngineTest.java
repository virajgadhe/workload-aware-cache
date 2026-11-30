package io.github.virajgadhe.cachemorph.cache;

import org.junit.jupiter.api.Test;

import java.util.Collection;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;

import io.github.virajgadhe.cachemorph.performance.PerformanceAnalyzer;
import io.github.virajgadhe.cachemorph.performance.PerformanceReport;

class CacheEngineTest {

    @Test
    void putAndGetWorksWithFifoPolicy() {
        CacheEngine<String, Integer> cache = new CacheEngine<>(3, new FifoPolicy<>());

        cache.put("A", 10);
        cache.put("B", 20);

        assertEquals(10, cache.get("A").orElseThrow());
        assertEquals(20, cache.get("B").orElseThrow());
    }

    @Test
    void fifoPolicyEvictsOldestEntry() {
        CacheEngine<String, Integer> cache = new CacheEngine<>(2, new FifoPolicy<>());

        cache.put("A", 10);
        cache.put("B", 20);
        cache.put("C", 30);

        assertFalse(cache.containsKey("A"));
        assertTrue(cache.containsKey("B"));
        assertTrue(cache.containsKey("C"));
    }

    @Test
    void fifoAccessDoesNotChangeInsertionOrder() {
        CacheEngine<String, Integer> cache = new CacheEngine<>(2, new FifoPolicy<>());

        cache.put("A", 10);
        cache.put("B", 20);

        cache.get("B");
        cache.put("C", 30);

        assertFalse(cache.containsKey("A"));
        assertTrue(cache.containsKey("B"));
        assertTrue(cache.containsKey("C"));
    }

    @Test
    void lruPolicyEvictsLeastRecentlyUsedEntry() {
        CacheEngine<String, Integer> cache = new CacheEngine<>(2, new LruPolicy<>());

        cache.put("A", 10);
        cache.put("B", 20);

        cache.get("A");
        cache.put("C", 30);

        assertFalse(cache.containsKey("B"));
        assertTrue(cache.containsKey("A"));
        assertTrue(cache.containsKey("C"));
    }

    @Test
    void updatingExistingEntryMakesItMostRecentlyUsed() {
        CacheEngine<String, Integer> cache = new CacheEngine<>(2, new LruPolicy<>());

        cache.put("A", 10);
        cache.put("B", 20);

        cache.put("A", 100);
        cache.put("C", 30);

        assertFalse(cache.containsKey("B"));
        assertTrue(cache.containsKey("A"));
        assertTrue(cache.containsKey("C"));

        assertEquals(100, cache.get("A").orElseThrow());
    }

    @Test
    void containsKeyDoesNotChangeLruOrder() {
        CacheEngine<String, Integer> cache = new CacheEngine<>(2, new LruPolicy<>());

        cache.put("A", 10);
        cache.put("B", 20);

        assertTrue(cache.containsKey("A"));

        cache.put("C", 30);

        assertFalse(cache.containsKey("A"));
        assertTrue(cache.containsKey("B"));
        assertTrue(cache.containsKey("C"));
    }

    @Test
    void getTracksCacheHits() {
        CacheEngine<String, Integer> cache = new CacheEngine<>(3, new FifoPolicy<>());

        cache.put("A", 10);
        cache.get("A");

        assertEquals(1, cache.getHitCount());
        assertEquals(0, cache.getMissCount());
    }

    @Test
    void getTracksCacheMisses() {
        CacheEngine<String, Integer> cache = new CacheEngine<>(3, new FifoPolicy<>());

        cache.get("A");

        assertEquals(0, cache.getHitCount());
        assertEquals(1, cache.getMissCount());
    }

    @Test
    void calculatesHitRatioCorrectly() {
        CacheEngine<String, Integer> cache = new CacheEngine<>(3, new FifoPolicy<>());

        cache.put("A", 10);

        cache.get("A");
        cache.get("B");
        cache.get("A");
        cache.get("C");

        assertEquals(0.5, cache.getHitRatio(), 0.0001);
    }

    @Test
    void hitRatioIsZeroWhenNoRequestsHaveBeenMade() {
        CacheEngine<String, Integer> cache = new CacheEngine<>(3, new FifoPolicy<>());

        assertEquals(0.0, cache.getHitRatio());
    }

    @Test
    void updatingExistingKeyDoesNotIncreaseCacheSize() {
        CacheEngine<String, Integer> cache = new CacheEngine<>(2, new FifoPolicy<>());

        cache.put("A", 10);
        cache.put("A", 100);

        assertEquals(1, cache.size());
        assertEquals(100, cache.get("A").orElseThrow());
    }

    @Test
    void evictionCountTracksActualEvictions() {
        CacheEngine<String, Integer> cache = new CacheEngine<>(2, new FifoPolicy<>());

        cache.put("A", 10);
        cache.put("B", 20);

        assertEquals(0, cache.getEvictionCount());

        cache.put("C", 30);

        assertEquals(1, cache.getEvictionCount());

        // Updating an existing entry is not an eviction.
        cache.put("C", 300);

        assertEquals(1, cache.getEvictionCount());

        cache.put("D", 40);

        assertEquals(2, cache.getEvictionCount());
    }

    @Test
    void switchingFromFifoToLruPreservesCacheEntries() {
        CacheEngine<String, Integer> cache = new CacheEngine<>(3, new FifoPolicy<>());

        cache.put("A", 10);
        cache.put("B", 20);
        cache.put("C", 30);

        cache.get("A");

        cache.switchPolicy(new LruPolicy<>());

        assertTrue(cache.containsKey("A"));
        assertTrue(cache.containsKey("B"));
        assertTrue(cache.containsKey("C"));

        cache.put("D", 40);

        assertFalse(cache.containsKey("B"));
        assertTrue(cache.containsKey("A"));
        assertTrue(cache.containsKey("C"));
        assertTrue(cache.containsKey("D"));
    }

    @Test
    void switchingFromLruToFifoPreservesInsertionOrder() {
        CacheEngine<String, Integer> cache = new CacheEngine<>(3, new LruPolicy<>());

        cache.put("A", 10);
        cache.put("B", 20);
        cache.put("C", 30);

        cache.get("A");

        cache.switchPolicy(new FifoPolicy<>());

        cache.put("D", 40);

        assertFalse(cache.containsKey("A"));
        assertTrue(cache.containsKey("B"));
        assertTrue(cache.containsKey("C"));
        assertTrue(cache.containsKey("D"));
    }

    @Test
    void switchingPolicyPreservesPerformanceCounters() {
        CacheEngine<String, Integer> cache = new CacheEngine<>(3, new FifoPolicy<>());

        cache.put("A", 10);

        cache.get("A");
        cache.get("B");

        cache.switchPolicy(new LruPolicy<>());

        assertEquals(1, cache.getHitCount());
        assertEquals(1, cache.getMissCount());
        assertEquals(0.5, cache.getHitRatio(), 0.0001);
    }

    @Test
    void constructorResetsProvidedPolicyState() {
        FifoPolicy<String, Integer> policy = new FifoPolicy<>();

        CacheEntry<String, Integer> staleEntry = new CacheEntry<>("STALE", -1, 1, 1, 1);

        policy.onInsert(staleEntry);

        CacheEngine<String, Integer> cache = new CacheEngine<>(2, policy);

        cache.put("A", 10);
        cache.put("B", 20);
        cache.put("C", 30);

        assertFalse(cache.containsKey("A"));
        assertTrue(cache.containsKey("B"));
        assertTrue(cache.containsKey("C"));
    }

    @Test
    void failedPolicyRebuildKeepsCurrentPolicyActive() {
        CacheEngine<String, Integer> cache = new CacheEngine<>(2, new FifoPolicy<>());

        cache.put("A", 10);
        cache.put("B", 20);

        assertThrows(
                IllegalStateException.class,
                () -> cache.switchPolicy(new FailingRebuildPolicy<>()));

        assertEquals(
                ReplacementPolicyType.FIFO,
                cache.getActivePolicyType());

        // The original FIFO policy should still be active.
        cache.put("C", 30);

        assertFalse(cache.containsKey("A"));
        assertTrue(cache.containsKey("B"));
        assertTrue(cache.containsKey("C"));
    }

    @Test
    void constructorRejectsInvalidCapacity() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new CacheEngine<String, Integer>(
                        0, new FifoPolicy<>()));
    }

    @Test
    void constructorRejectsNullPolicy() {
        assertThrows(
                NullPointerException.class,
                () -> new CacheEngine<String, Integer>(3, null));
    }

    @Test
    void putRejectsNullKeyAndValue() {
        CacheEngine<String, Integer> cache = new CacheEngine<>(3, new FifoPolicy<>());

        assertThrows(
                NullPointerException.class,
                () -> cache.put(null, 10));

        assertThrows(
                NullPointerException.class,
                () -> cache.put("A", null));
    }

    @Test
    void getRejectsNullKey() {
        CacheEngine<String, Integer> cache = new CacheEngine<>(3, new FifoPolicy<>());

        assertThrows(
                NullPointerException.class,
                () -> cache.get(null));
    }

    @Test
    void switchingPolicyRejectsNull() {
        CacheEngine<String, Integer> cache = new CacheEngine<>(3, new FifoPolicy<>());

        assertThrows(
                NullPointerException.class,
                () -> cache.switchPolicy(null));
    }

    @Test
    void getReturnsEmptyForMissingKey() {
        CacheEngine<String, Integer> cache = new CacheEngine<>(3, new FifoPolicy<>());

        assertTrue(cache.get("A").isEmpty());
    }

    @Test
    void fifoUpdatingExistingKeyPreservesInsertionOrder() {
        CacheEngine<String, Integer> cache = new CacheEngine<>(2, new FifoPolicy<>());

        cache.put("A", 10);
        cache.put("B", 20);

        cache.put("A", 100);
        cache.put("C", 30);

        assertFalse(cache.containsKey("A"));
        assertTrue(cache.containsKey("B"));
        assertTrue(cache.containsKey("C"));
    }

    @Test
    void fifoRepeatedUpdatesDoNotCreateDuplicateEntries() {
        CacheEngine<String, Integer> cache = new CacheEngine<>(2, new FifoPolicy<>());

        cache.put("A", 10);
        cache.put("B", 20);

        cache.put("A", 100);

        cache.put("C", 30);
        cache.put("D", 40);
        cache.put("E", 50);

        assertFalse(cache.containsKey("A"));
        assertFalse(cache.containsKey("B"));
        assertFalse(cache.containsKey("C"));

        assertTrue(cache.containsKey("D"));
        assertTrue(cache.containsKey("E"));

        assertEquals(2, cache.size());
    }

    @Test
    void lruPutAndGetReturnsStoredValues() {
        CacheEngine<String, Integer> cache = new CacheEngine<>(3, new LruPolicy<>());

        cache.put("A", 10);
        cache.put("B", 20);

        assertEquals(10, cache.get("A").orElseThrow());
        assertEquals(20, cache.get("B").orElseThrow());
    }

    @Test
    void lruRepeatedAccessMaintainsCorrectRecencyOrder() {
        CacheEngine<String, Integer> cache = new CacheEngine<>(3, new LruPolicy<>());

        cache.put("A", 10);
        cache.put("B", 20);
        cache.put("C", 30);

        cache.get("A");
        cache.get("B");
        cache.get("A");

        cache.put("D", 40);

        assertFalse(cache.containsKey("C"));
        assertTrue(cache.containsKey("A"));
        assertTrue(cache.containsKey("B"));
        assertTrue(cache.containsKey("D"));
    }

    @Test
    void lruAccessingMostRecentlyUsedEntryKeepsListValid() {
        CacheEngine<String, Integer> cache = new CacheEngine<>(3, new LruPolicy<>());

        cache.put("A", 10);
        cache.put("B", 20);
        cache.put("C", 30);

        cache.get("C");

        cache.put("D", 40);

        assertFalse(cache.containsKey("A"));
        assertTrue(cache.containsKey("B"));
        assertTrue(cache.containsKey("C"));
        assertTrue(cache.containsKey("D"));
    }

    @Test
    void lruMissingKeyAccessDoesNotChangeRecency() {
        CacheEngine<String, Integer> cache = new CacheEngine<>(2, new LruPolicy<>());

        cache.put("A", 10);
        cache.put("B", 20);

        cache.get("X");

        cache.put("C", 30);

        assertFalse(cache.containsKey("A"));
        assertTrue(cache.containsKey("B"));
        assertTrue(cache.containsKey("C"));
    }

    @Test
    void cacheNeverExceedsConfiguredCapacity() {
        CacheEngine<String, Integer> cache = new CacheEngine<>(2, new LruPolicy<>());

        cache.put("A", 10);
        cache.put("B", 20);
        cache.put("C", 30);
        cache.put("D", 40);

        assertEquals(2, cache.size());
        assertEquals(2, cache.capacity());
    }

    @Test
    void capacityOneEvictsPreviousEntry() {
        CacheEngine<String, Integer> fifoCache = new CacheEngine<>(1, new FifoPolicy<>());

        fifoCache.put("A", 10);
        fifoCache.put("B", 20);

        assertFalse(fifoCache.containsKey("A"));
        assertTrue(fifoCache.containsKey("B"));

        CacheEngine<String, Integer> lruCache = new CacheEngine<>(1, new LruPolicy<>());

        lruCache.put("A", 10);
        lruCache.put("B", 20);

        assertFalse(lruCache.containsKey("A"));
        assertTrue(lruCache.containsKey("B"));
    }

    @Test
    void constructorRejectsNegativeCapacity() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new CacheEngine<String, Integer>(
                        -1, new FifoPolicy<>()));
    }

    @Test
    void containsKeyRejectsNullKey() {
        CacheEngine<String, Integer> cache = new CacheEngine<>(3, new FifoPolicy<>());

        assertThrows(
                NullPointerException.class,
                () -> cache.containsKey(null));
    }

    @Test
    void lfuPolicyEvictsLeastFrequentlyUsedEntry() {

        CacheEngine<String, Integer> cache = new CacheEngine<>(3, new LfuPolicy<>());

        cache.put("A", 10);
        cache.put("B", 20);
        cache.put("C", 30);

        cache.get("A");
        cache.get("A");
        cache.get("B");

        cache.put("D", 40);

        assertTrue(cache.containsKey("A"));
        assertTrue(cache.containsKey("B"));
        assertFalse(cache.containsKey("C"));
        assertTrue(cache.containsKey("D"));
    }

    @Test
    void lfuPolicyUsesLruToBreakFrequencyTies() {

        CacheEngine<String, Integer> cache = new CacheEngine<>(3, new LfuPolicy<>());

        cache.put("A", 10);
        cache.put("B", 20);
        cache.put("C", 30);

        cache.get("A");
        cache.get("B");
        cache.get("C");

        cache.put("D", 40);

        assertFalse(cache.containsKey("A"));
        assertTrue(cache.containsKey("B"));
        assertTrue(cache.containsKey("C"));
        assertTrue(cache.containsKey("D"));
    }

    @Test
    void updatingExistingKeyIncreasesLfuFrequency() {

        CacheEngine<String, Integer> cache = new CacheEngine<>(2, new LfuPolicy<>());

        cache.put("A", 10);
        cache.put("B", 20);

        cache.put("A", 100);
        cache.put("C", 30);

        assertTrue(cache.containsKey("A"));
        assertFalse(cache.containsKey("B"));
        assertTrue(cache.containsKey("C"));

        assertEquals(100, cache.get("A").orElseThrow());
    }

    @Test
    void switchingFromFifoToLfuPreservesAccessFrequency() {

        CacheEngine<String, Integer> cache = new CacheEngine<>(3, new FifoPolicy<>());

        cache.put("A", 10);
        cache.put("B", 20);
        cache.put("C", 30);

        cache.get("A");
        cache.get("A");
        cache.get("B");

        cache.switchPolicy(new LfuPolicy<>());

        cache.put("D", 40);

        assertTrue(cache.containsKey("A"));
        assertTrue(cache.containsKey("B"));
        assertFalse(cache.containsKey("C"));
        assertTrue(cache.containsKey("D"));
    }

    @Test
    void switchingFromLfuToFifoRestoresInsertionOrder() {

        CacheEngine<String, Integer> cache = new CacheEngine<>(3, new LfuPolicy<>());

        cache.put("A", 10);
        cache.put("B", 20);
        cache.put("C", 30);

        cache.get("A");
        cache.get("A");

        cache.switchPolicy(new FifoPolicy<>());

        cache.put("D", 40);

        assertFalse(cache.containsKey("A"));
        assertTrue(cache.containsKey("B"));
        assertTrue(cache.containsKey("C"));
        assertTrue(cache.containsKey("D"));
    }

    @Test
    void putPublishesInsertAndUpdateEvents() {

        List<CacheEvent<String>> events = new ArrayList<>();

        CacheEngine<String, Integer> cache = new CacheEngine<>(3, new FifoPolicy<>(), events::add);

        cache.put("A", 10);
        cache.put("A", 100);

        assertEquals(2, events.size());

        assertEquals(1, events.get(0).sequence());
        assertEquals(CacheEvent.Operation.PUT, events.get(0).operation());
        assertEquals("A", events.get(0).key());
        assertEquals(CacheEvent.Outcome.INSERT, events.get(0).outcome());

        assertEquals(2, events.get(1).sequence());
        assertEquals(CacheEvent.Operation.PUT, events.get(1).operation());
        assertEquals("A", events.get(1).key());
        assertEquals(CacheEvent.Outcome.UPDATE, events.get(1).outcome());
    }

    @Test
    void getPublishesHitAndMissEvents() {

        List<CacheEvent<String>> events = new ArrayList<>();

        CacheEngine<String, Integer> cache = new CacheEngine<>(3, new FifoPolicy<>(), events::add);

        cache.put("A", 10);
        cache.get("A");
        cache.get("B");

        assertEquals(3, events.size());

        assertEquals(CacheEvent.Outcome.INSERT, events.get(0).outcome());
        assertEquals(CacheEvent.Outcome.HIT, events.get(1).outcome());
        assertEquals(CacheEvent.Outcome.MISS, events.get(2).outcome());
    }

    @Test
    void eventSequenceIncreasesAcrossDifferentOperations() {

        List<CacheEvent<String>> events = new ArrayList<>();

        CacheEngine<String, Integer> cache = new CacheEngine<>(3, new FifoPolicy<>(), events::add);

        cache.put("A", 10);
        cache.get("A");
        cache.get("B");
        cache.put("A", 100);

        assertEquals(4, events.size());

        for (int i = 0; i < events.size(); i++) {
            assertEquals(i + 1, events.get(i).sequence());
        }
    }

    @Test
    void containsKeyDoesNotPublishEvent() {

        List<CacheEvent<String>> events = new ArrayList<>();

        CacheEngine<String, Integer> cache = new CacheEngine<>(3, new FifoPolicy<>(), events::add);

        cache.put("A", 10);

        assertTrue(cache.containsKey("A"));
        assertFalse(cache.containsKey("B"));

        assertEquals(1, events.size());
    }

    @Test
    void switchingPolicyDoesNotPublishEvent() {

        List<CacheEvent<String>> events = new ArrayList<>();

        CacheEngine<String, Integer> cache = new CacheEngine<>(3, new FifoPolicy<>(), events::add);

        cache.put("A", 10);

        cache.switchPolicy(new LruPolicy<>());

        assertEquals(1, events.size());
        assertEquals(1, events.get(0).sequence());
    }

    @Test
    void invalidRequestsDoNotPublishEvents() {

        List<CacheEvent<String>> events = new ArrayList<>();

        CacheEngine<String, Integer> cache = new CacheEngine<>(3, new FifoPolicy<>(), events::add);

        assertThrows(
                NullPointerException.class,
                () -> cache.put(null, 10));

        assertThrows(
                NullPointerException.class,
                () -> cache.get(null));

        assertTrue(events.isEmpty());

        cache.put("A", 10);

        assertEquals(1, events.size());
        assertEquals(1, events.get(0).sequence());
    }

    @Test
    void constructorRejectsNullEventListener() {

        assertThrows(
                NullPointerException.class,
                () -> new CacheEngine<String, Integer>(
                        3,
                        new FifoPolicy<>(),
                        null));
    }

    @Test
    void reportsInitiallyActiveReplacementPolicy() {

        CacheEngine<String, Integer> fifoCache = new CacheEngine<>(3, new FifoPolicy<>());

        CacheEngine<String, Integer> lruCache = new CacheEngine<>(3, new LruPolicy<>());

        CacheEngine<String, Integer> lfuCache = new CacheEngine<>(3, new LfuPolicy<>());

        assertEquals(
                ReplacementPolicyType.FIFO,
                fifoCache.getActivePolicyType());

        assertEquals(
                ReplacementPolicyType.LRU,
                lruCache.getActivePolicyType());

        assertEquals(
                ReplacementPolicyType.LFU,
                lfuCache.getActivePolicyType());
    }

    @Test
    void reportsActivePolicyAfterSuccessfulSwitches() {

        CacheEngine<String, Integer> cache = new CacheEngine<>(3, new FifoPolicy<>());

        assertEquals(
                ReplacementPolicyType.FIFO,
                cache.getActivePolicyType());

        cache.switchPolicy(new LruPolicy<>());

        assertEquals(
                ReplacementPolicyType.LRU,
                cache.getActivePolicyType());

        cache.switchPolicy(new LfuPolicy<>());

        assertEquals(
                ReplacementPolicyType.LFU,
                cache.getActivePolicyType());
    }

    @Test
    void performanceAnalyzerTracksGetAndPutRequests() {

        PerformanceAnalyzer analyzer = new PerformanceAnalyzer();
        List<CacheEvent<String>> events = new ArrayList<>();

        CacheEngine<String, Integer> cache = new CacheEngine<>(
                2,
                new FifoPolicy<>(),
                events::add,
                analyzer);

        cache.put("A", 10);
        cache.put("B", 20);

        assertEquals(10, cache.get("A").orElseThrow());
        assertTrue(cache.get("C").isEmpty());

        cache.put("C", 30);

        PerformanceReport report = analyzer.getCurrentReport();

        assertEquals(5, report.getRequestCount());
        assertEquals(1, report.getHitCount());
        assertEquals(1, report.getMissCount());
        assertEquals(1, report.getEvictionCount());

        assertEquals(5, events.size());

        assertTrue(report.getTotalRequestProcessingNanos() >= 0);
        assertTrue(report.getMinimumRequestProcessingNanos() >= 0);
        assertTrue(
                report.getMaximumRequestProcessingNanos() >= report.getMinimumRequestProcessingNanos());
    }

    @Test
    void containsKeyDoesNotContributeToPerformanceMetrics() {

        PerformanceAnalyzer analyzer = new PerformanceAnalyzer();

        CacheEngine<String, Integer> cache = new CacheEngine<>(
                3,
                new FifoPolicy<>(),
                event -> {
                },
                analyzer);

        cache.put("A", 10);

        cache.containsKey("A");
        cache.containsKey("B");

        PerformanceReport report = analyzer.getCurrentReport();

        assertEquals(1, report.getRequestCount());
        assertEquals(0, report.getHitCount());
        assertEquals(0, report.getMissCount());
    }

    @Test
    void successfulPolicySwitchRecordsPerformanceMetrics() {

        PerformanceAnalyzer analyzer = new PerformanceAnalyzer();

        CacheEngine<String, Integer> cache = new CacheEngine<>(
                3,
                new FifoPolicy<>(),
                event -> {
                },
                analyzer);

        cache.put("A", 10);

        cache.switchPolicy(new LruPolicy<>());

        PerformanceReport report = analyzer.getCurrentReport();

        assertEquals(1, report.getSuccessfulSwitchCount());
        assertEquals(0, report.getFailedSwitchCount());

        assertTrue(
                report.getTotalSuccessfulSwitchingOverheadNanos() >= 0);

        assertEquals(
                ReplacementPolicyType.LRU,
                cache.getActivePolicyType());
    }

    @Test
    void failedPolicySwitchRecordsFailureMetrics() {

        PerformanceAnalyzer analyzer = new PerformanceAnalyzer();

        CacheEngine<String, Integer> cache = new CacheEngine<>(
                3,
                new FifoPolicy<>(),
                event -> {
                },
                analyzer);

        cache.put("A", 10);

        assertThrows(
                IllegalStateException.class,
                () -> cache.switchPolicy(new FailingRebuildPolicy<>()));

        PerformanceReport report = analyzer.getCurrentReport();

        assertEquals(0, report.getSuccessfulSwitchCount());
        assertEquals(1, report.getFailedSwitchCount());

        assertTrue(
                report.getTotalFailedSwitchingOverheadNanos() >= 0);

        assertEquals(
                ReplacementPolicyType.FIFO,
                cache.getActivePolicyType());

        assertEquals(10, cache.get("A").orElseThrow());
    }

    @Test
    void switchingToSamePolicyInstanceDoesNotRecordSwitchMetrics() {

        PerformanceAnalyzer analyzer = new PerformanceAnalyzer();
        FifoPolicy<String, Integer> policy = new FifoPolicy<>();

        CacheEngine<String, Integer> cache = new CacheEngine<>(
                3,
                policy,
                event -> {
                },
                analyzer);

        cache.switchPolicy(policy);

        PerformanceReport report = analyzer.getCurrentReport();

        assertEquals(0, report.getSuccessfulSwitchCount());
        assertEquals(0, report.getFailedSwitchCount());
    }

    @Test
    void constructorRejectsNullPerformanceMetricsListener() {

        assertThrows(
                NullPointerException.class,
                () -> new CacheEngine<String, Integer>(
                        3,
                        new FifoPolicy<>(),
                        event -> {
                        },
                        null));
    }

     @Test
    void recordsPutMetricsWhenEventListenerThrowsAfterMutation() {

        PerformanceAnalyzer analyzer = new PerformanceAnalyzer();

        IllegalStateException listenerFailure =
                new IllegalStateException("Simulated event listener failure");

        CacheEngine<String, Integer> cache = new CacheEngine<>(
                2,
                new FifoPolicy<>(),
                event -> {
                    throw listenerFailure;
                },
                analyzer);

        IllegalStateException thrown = assertThrows(
                IllegalStateException.class,
                () -> cache.put("A", 10));

        assertSame(listenerFailure, thrown);

        assertTrue(cache.containsKey("A"));

        PerformanceReport report = analyzer.getCurrentReport();

        assertEquals(1, report.getRequestCount());
        assertEquals(0, report.getHitCount());
        assertEquals(0, report.getMissCount());
    }

     @Test
    void recordsGetMissMetricsWhenEventListenerThrows() {

        PerformanceAnalyzer analyzer = new PerformanceAnalyzer();

        IllegalStateException listenerFailure =
                new IllegalStateException("Simulated event listener failure");

        CacheEngine<String, Integer> cache = new CacheEngine<>(
                2,
                new FifoPolicy<>(),
                event -> {
                    throw listenerFailure;
                },
                analyzer);

        IllegalStateException thrown = assertThrows(
                IllegalStateException.class,
                () -> cache.get("missing"));

        assertSame(listenerFailure, thrown);

        assertEquals(1, cache.getMissCount());

        PerformanceReport report = analyzer.getCurrentReport();

        assertEquals(1, report.getRequestCount());
        assertEquals(1, report.getMissCount());
        assertEquals(0, report.getHitCount());
    }

    @Test
    void cacheSnapshotReturnsImmutableEntriesInInsertionOrder() {

        CacheEngine<String, Integer> cache = new CacheEngine<>(3, new FifoPolicy<>());

        cache.put("A", 10);
        cache.put("B", 20);
        cache.get("A");

        List<CacheEntrySnapshot<String, Integer>> snapshot = cache.getCacheSnapshot();

        assertEquals(
                List.of("A", "B"),
                snapshot.stream()
                        .map(CacheEntrySnapshot::key)
                        .toList());

        CacheEntrySnapshot<String, Integer> first = snapshot.get(0);

        assertEquals(10, first.value());
        assertEquals(2, first.accessCount());
        assertEquals(1, first.insertionOrder());
        assertEquals(3, first.lastAccessOrder());

        assertThrows(
                UnsupportedOperationException.class,
                () -> snapshot.add(
                        new CacheEntrySnapshot<>("C", 30, 1, 3, 3)));

        // Later cache updates must not change the captured metadata.
        cache.put("A", 100);

        assertEquals(10, first.value());
        assertEquals(2, first.accessCount());
        assertEquals(3, first.lastAccessOrder());
    }

    @Test
    void evictionHistoryRecordsActualVictimAndTriggeringPut() {

        CacheEngine<String, Integer> cache = new CacheEngine<>(
                2,
                new FifoPolicy<>(),
                event -> {
                },
                new PerformanceAnalyzer(),
                true);

        cache.put("A", 10);
        cache.put("B", 20);
        cache.get("A");
        cache.put("C", 30);

        assertFalse(cache.containsKey("A"));
        assertTrue(cache.containsKey("B"));
        assertTrue(cache.containsKey("C"));

        List<CacheEvictionRecord<String, Integer>> history = cache.getEvictionHistory();

        assertEquals(1, history.size());

        CacheEvictionRecord<String, Integer> eviction = history.get(0);

        assertEquals(4, eviction.eventSequence());
        assertEquals("A", eviction.evictedEntry().key());
        assertEquals(10, eviction.evictedEntry().value());
        assertEquals(2, eviction.evictedEntry().accessCount());
        assertEquals(1, eviction.evictedEntry().insertionOrder());
        assertEquals(3, eviction.evictedEntry().lastAccessOrder());

        assertEquals("C", eviction.insertedKey());
        assertEquals(30, eviction.insertedValue());
        assertEquals(ReplacementPolicyType.FIFO, eviction.activePolicy());

        assertThrows(
                UnsupportedOperationException.class,
                () -> history.add(eviction));
    }

    @Test
    void evictionHistoryIsNotRecordedByDefault() {

        CacheEngine<String, Integer> cache = new CacheEngine<>(1, new FifoPolicy<>());

        cache.put("A", 10);
        cache.put("B", 20);

        assertEquals(1, cache.getEvictionCount());
        assertTrue(cache.getEvictionHistory().isEmpty());
    }

    @Test
    void failedPolicyRegistrationDoesNotLeaveStorageAndPolicyOutOfSync() {

        CacheEngine<String, Integer> cache = new CacheEngine<>(
                2,
                new FailingInsertPolicy());

        cache.put("A", 10);
        cache.put("B", 20);

        assertThrows(
                IllegalStateException.class,
                () -> cache.put("C", 30));

        assertFalse(cache.containsKey("C"));
        assertTrue(cache.containsKey("B"));
        assertEquals(1, cache.size());
        assertEquals(1, cache.getEvictionCount());

        cache.put("D", 40);

        assertTrue(cache.containsKey("B"));
        assertTrue(cache.containsKey("D"));
        assertEquals(2, cache.size());
    }

    private static final class FailingInsertPolicy
            implements ReplacementPolicy<String, Integer> {

        private final FifoPolicy<String, Integer> delegate =
                new FifoPolicy<>();

        @Override
        public void onInsert(CacheEntry<String, Integer> entry) {

            if ("C".equals(entry.getKey())) {
                throw new IllegalStateException(
                        "Simulated policy registration failure");
            }

            delegate.onInsert(entry);
        }

        @Override
        public void onAccess(CacheEntry<String, Integer> entry) {
            delegate.onAccess(entry);
        }

        @Override
        public void onRemove(CacheEntry<String, Integer> entry) {
            delegate.onRemove(entry);
        }

        @Override
        public Optional<CacheEntry<String, Integer>> selectVictim() {
            return delegate.selectVictim();
        }

        @Override
        public void rebuild(Collection<CacheEntry<String, Integer>> entries) {
            delegate.rebuild(entries);
        }

        @Override
        public ReplacementPolicyType getType() {
            return delegate.getType();
        }
    }

    private static final class FailingRebuildPolicy<K, V>
            implements ReplacementPolicy<K, V> {

        @Override
        public void onInsert(CacheEntry<K, V> entry) {
        }

        @Override
        public void onAccess(CacheEntry<K, V> entry) {
        }

        @Override
        public void onRemove(CacheEntry<K, V> entry) {
        }

        @Override
        public Optional<CacheEntry<K, V>> selectVictim() {
            return Optional.empty();
        }

        @Override
        public void rebuild(Collection<CacheEntry<K, V>> entries) {
            throw new IllegalStateException("Simulated rebuild failure");
        }

        @Override
        public ReplacementPolicyType getType() {
            return ReplacementPolicyType.FIFO;
        }
    }
}
