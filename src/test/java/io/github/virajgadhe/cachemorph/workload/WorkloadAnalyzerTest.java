package io.github.virajgadhe.cachemorph.workload;

import io.github.virajgadhe.cachemorph.cache.CacheEngine;
import io.github.virajgadhe.cachemorph.cache.CacheEvent;
import io.github.virajgadhe.cachemorph.cache.FifoPolicy;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class WorkloadAnalyzerTest {

    private long nextSequence = 1;

    @Test
    void emptyAnalyzerProducesEmptyProfile() {
        WorkloadAnalyzer<String> analyzer = new WorkloadAnalyzer<>(5);

        WorkloadProfile<String> profile = analyzer.getCurrentProfile();

        assertEquals(0, profile.getRequestCount());
        assertEquals(0, profile.getReadCount());
        assertEquals(0, profile.getWriteCount());
        assertEquals(0, profile.getHitCount());
        assertEquals(0, profile.getMissCount());
        assertEquals(0, profile.getInsertCount());
        assertEquals(0, profile.getUpdateCount());
        assertEquals(0, profile.getUniqueKeyCount());
        assertTrue(profile.getKeyFrequencies().isEmpty());
    }

    @Test
    void constructorRejectsNonPositiveWindowCapacity() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new WorkloadAnalyzer<String>(0));

        assertThrows(
                IllegalArgumentException.class,
                () -> new WorkloadAnalyzer<String>(-1));
    }

    @Test
    void countsGetAndPutOperations() {
        WorkloadAnalyzer<String> analyzer = new WorkloadAnalyzer<>(10);

        analyzer.onEvent(getHit("A"));
        analyzer.onEvent(getMiss("B"));
        analyzer.onEvent(getHit("A"));
        analyzer.onEvent(putInsert("C"));
        analyzer.onEvent(putUpdate("A"));

        WorkloadProfile<String> profile = analyzer.getCurrentProfile();

        assertEquals(5, profile.getRequestCount());
        assertEquals(3, profile.getReadCount());
        assertEquals(2, profile.getWriteCount());
    }

    @Test
    void countsHitMissInsertAndUpdateOutcomes() {
        WorkloadAnalyzer<String> analyzer = new WorkloadAnalyzer<>(10);

        analyzer.onEvent(getHit("A"));
        analyzer.onEvent(getHit("A"));
        analyzer.onEvent(getMiss("B"));
        analyzer.onEvent(putInsert("C"));
        analyzer.onEvent(putUpdate("D"));

        WorkloadProfile<String> profile = analyzer.getCurrentProfile();

        assertEquals(2, profile.getHitCount());
        assertEquals(1, profile.getMissCount());
        assertEquals(1, profile.getInsertCount());
        assertEquals(1, profile.getUpdateCount());
    }

    @Test
    void everyOutcomeContributesToKeyFrequency() {
        WorkloadAnalyzer<String> analyzer = new WorkloadAnalyzer<>(10);

        analyzer.onEvent(getHit("A"));
        analyzer.onEvent(getMiss("A"));
        analyzer.onEvent(putInsert("A"));
        analyzer.onEvent(putUpdate("A"));
        analyzer.onEvent(getMiss("B"));

        Map<String, Long> frequencies = analyzer.getCurrentProfile().getKeyFrequencies();

        assertEquals(Map.of("A", 4L, "B", 1L), frequencies);
    }

    @Test
    void calculatesUniqueKeyCount() {
        WorkloadAnalyzer<String> analyzer = new WorkloadAnalyzer<>(10);

        analyzer.onEvent(getHit("A"));
        analyzer.onEvent(getHit("A"));
        analyzer.onEvent(getMiss("B"));
        analyzer.onEvent(putInsert("C"));
        analyzer.onEvent(putUpdate("C"));

        assertEquals(3, analyzer.getCurrentProfile().getUniqueKeyCount());
    }

    @Test
    void calculatesReuseRate() {
        WorkloadAnalyzer<String> analyzer = new WorkloadAnalyzer<>(10);

        analyzer.onEvent(getHit("A"));
        analyzer.onEvent(getHit("A"));
        analyzer.onEvent(getHit("A"));
        analyzer.onEvent(getMiss("B"));

        // 4 requests, 2 distinct keys: (4 - 2) / 4
        assertEquals(0.5, analyzer.getCurrentProfile().getReuseRate(), 0.0001);
    }

    @Test
    void reuseRateIsZeroWhenAllKeysAreDistinct() {
        WorkloadAnalyzer<String> analyzer = new WorkloadAnalyzer<>(10);

        analyzer.onEvent(putInsert("A"));
        analyzer.onEvent(putInsert("B"));
        analyzer.onEvent(putInsert("C"));

        assertEquals(0.0, analyzer.getCurrentProfile().getReuseRate(), 0.0001);
    }

    @Test
    void reuseRateIsZeroForEmptyWindow() {
        WorkloadAnalyzer<String> analyzer = new WorkloadAnalyzer<>(10);

        assertEquals(0.0, analyzer.getCurrentProfile().getReuseRate());
    }

    @Test
    void evictedEventContributionIsRemovedFromAllStatistics() {
        WorkloadAnalyzer<String> analyzer = new WorkloadAnalyzer<>(3);

        analyzer.onEvent(getHit("A"));
        analyzer.onEvent(getMiss("B"));
        analyzer.onEvent(putInsert("C"));

        // Evicts GET/HIT for A.
        analyzer.onEvent(putUpdate("D"));

        WorkloadProfile<String> profile = analyzer.getCurrentProfile();

        assertEquals(3, profile.getRequestCount());
        assertEquals(1, profile.getReadCount());
        assertEquals(2, profile.getWriteCount());
        assertEquals(0, profile.getHitCount());
        assertEquals(1, profile.getMissCount());
        assertEquals(1, profile.getInsertCount());
        assertEquals(1, profile.getUpdateCount());
        assertEquals(
                Map.of("B", 1L, "C", 1L, "D", 1L),
                profile.getKeyFrequencies());
    }

    @Test
    void removesKeyWhenItsFinalOccurrenceIsEvicted() {
        WorkloadAnalyzer<String> analyzer = new WorkloadAnalyzer<>(2);

        analyzer.onEvent(getHit("A"));
        analyzer.onEvent(getHit("B"));

        // Evicts the only event for A.
        analyzer.onEvent(getHit("C"));

        WorkloadProfile<String> profile = analyzer.getCurrentProfile();

        assertFalse(profile.getKeyFrequencies().containsKey("A"));
        assertEquals(
                Map.of("B", 1L, "C", 1L),
                profile.getKeyFrequencies());
        assertEquals(2, profile.getUniqueKeyCount());
    }

    @Test
    void keepsKeyWhenEvictedEventIsNotItsFinalOccurrence() {
        WorkloadAnalyzer<String> analyzer = new WorkloadAnalyzer<>(3);

        analyzer.onEvent(getHit("A"));
        analyzer.onEvent(getHit("B"));
        analyzer.onEvent(getHit("A"));

        // Evicts the first A; the second A remains in the window.
        analyzer.onEvent(getHit("C"));

        assertEquals(
                Map.of("A", 1L, "B", 1L, "C", 1L),
                analyzer.getCurrentProfile().getKeyFrequencies());

        // Evicts B, the final occurrence of B.
        analyzer.onEvent(getHit("D"));

        assertEquals(
                Map.of("A", 1L, "C", 1L, "D", 1L),
                analyzer.getCurrentProfile().getKeyFrequencies());
    }

    @Test
    void evictedAndNewEventsForSameKeyKeepFrequencyStable() {
        WorkloadAnalyzer<String> analyzer = new WorkloadAnalyzer<>(2);

        analyzer.onEvent(getHit("A"));
        analyzer.onEvent(getHit("A"));
        analyzer.onEvent(getHit("A"));
        analyzer.onEvent(getHit("A"));

        WorkloadProfile<String> profile = analyzer.getCurrentProfile();

        assertEquals(2, profile.getRequestCount());
        assertEquals(Map.of("A", 2L), profile.getKeyFrequencies());
        assertEquals(0.5, profile.getReuseRate(), 0.0001);
    }

    @Test
    void keyReturnsToFrequencyMapAfterBeingRemoved() {
        WorkloadAnalyzer<String> analyzer = new WorkloadAnalyzer<>(1);

        analyzer.onEvent(getHit("A"));
        analyzer.onEvent(getHit("B"));

        assertEquals(
                Map.of("B", 1L),
                analyzer.getCurrentProfile().getKeyFrequencies());

        analyzer.onEvent(getHit("A"));

        assertEquals(
                Map.of("A", 1L),
                analyzer.getCurrentProfile().getKeyFrequencies());
    }

    @Test
    void windowOfOneDescribesOnlyTheLatestEvent() {
        WorkloadAnalyzer<String> analyzer = new WorkloadAnalyzer<>(1);

        analyzer.onEvent(getHit("A"));
        analyzer.onEvent(putInsert("B"));

        WorkloadProfile<String> profile = analyzer.getCurrentProfile();

        assertEquals(1, profile.getRequestCount());
        assertEquals(0, profile.getReadCount());
        assertEquals(1, profile.getWriteCount());
        assertEquals(0, profile.getHitCount());
        assertEquals(1, profile.getInsertCount());
    }

    @Test
    void countersStayConsistentAndNonNegativeAcrossLongRollingRun() {
        int windowCapacity = 5;
        String[] keys = { "A", "B", "C", "D", "E", "F" };

        WorkloadAnalyzer<String> analyzer = new WorkloadAnalyzer<>(windowCapacity);
        Random random = new Random(42);
        List<CacheEvent<String>> history = new ArrayList<>();

        for (int count = 1; count <= 1000; count++) {

            CacheEvent<String> event = randomEvent(random, keys);

            history.add(event);
            analyzer.onEvent(event);

            WorkloadProfile<String> profile = analyzer.getCurrentProfile();
            List<CacheEvent<String>> expectedWindow = history.subList(
                    Math.max(0, count - windowCapacity),
                    count);

            assertProfileIsConsistent(profile);
            assertProfileMatchesRecount(profile, expectedWindow);
        }
    }

    @Test
    void profileSnapshotKeyFrequenciesAreUnmodifiable() {
        WorkloadAnalyzer<String> analyzer = new WorkloadAnalyzer<>(5);

        analyzer.onEvent(getHit("A"));

        Map<String, Long> frequencies = analyzer.getCurrentProfile().getKeyFrequencies();

        assertThrows(
                UnsupportedOperationException.class,
                () -> frequencies.put("B", 1L));

        assertThrows(
                UnsupportedOperationException.class,
                () -> frequencies.remove("A"));

        assertThrows(
                UnsupportedOperationException.class,
                frequencies::clear);

        assertEquals(
                Map.of("A", 1L),
                analyzer.getCurrentProfile().getKeyFrequencies());
    }

    @Test
    void profileSnapshotIsNotAffectedByLaterEvents() {
        WorkloadAnalyzer<String> analyzer = new WorkloadAnalyzer<>(2);

        analyzer.onEvent(getHit("A"));
        analyzer.onEvent(getMiss("B"));

        WorkloadProfile<String> snapshot = analyzer.getCurrentProfile();

        analyzer.onEvent(putInsert("C"));
        analyzer.onEvent(putInsert("D"));

        assertEquals(2, snapshot.getRequestCount());
        assertEquals(2, snapshot.getReadCount());
        assertEquals(1, snapshot.getHitCount());
        assertEquals(1, snapshot.getMissCount());
        assertEquals(
                Map.of("A", 1L, "B", 1L),
                snapshot.getKeyFrequencies());

        assertEquals(
                Map.of("C", 1L, "D", 1L),
                analyzer.getCurrentProfile().getKeyFrequencies());
    }

    @Test
    void onEventRejectsNullEvent() {
        WorkloadAnalyzer<String> analyzer = new WorkloadAnalyzer<>(3);

        analyzer.onEvent(getHit("A"));

        assertThrows(
                NullPointerException.class,
                () -> analyzer.onEvent(null));

        // The rejected event must not disturb existing statistics.
        WorkloadProfile<String> profile = analyzer.getCurrentProfile();

        assertEquals(1, profile.getRequestCount());
        assertEquals(Map.of("A", 1L), profile.getKeyFrequencies());
    }

    @Test
    void analyzerObservesRealCacheEngineEvents() {
        WorkloadAnalyzer<String> analyzer = new WorkloadAnalyzer<>(10);
        CacheEngine<String, Integer> cache = new CacheEngine<>(
                2, new FifoPolicy<>(), analyzer);

        cache.put("A", 10);
        cache.put("B", 20);
        cache.get("A");
        cache.get("C");
        cache.put("A", 100);

        WorkloadProfile<String> profile = analyzer.getCurrentProfile();

        assertEquals(5, profile.getRequestCount());
        assertEquals(2, profile.getReadCount());
        assertEquals(3, profile.getWriteCount());
        assertEquals(1, profile.getHitCount());
        assertEquals(1, profile.getMissCount());
        assertEquals(2, profile.getInsertCount());
        assertEquals(1, profile.getUpdateCount());
        assertEquals(
                Map.of("A", 3L, "B", 1L, "C", 1L),
                profile.getKeyFrequencies());
        assertEquals(3, profile.getUniqueKeyCount());
        assertEquals(0.4, profile.getReuseRate(), 0.0001);
    }

    @Test
    void analyzerRollsWindowOverRealCacheEngineEvents() {
        WorkloadAnalyzer<String> analyzer = new WorkloadAnalyzer<>(3);
        CacheEngine<String, Integer> cache = new CacheEngine<>(
                2, new FifoPolicy<>(), analyzer);

        cache.put("A", 10);
        cache.put("B", 20);
        cache.put("C", 30);
        cache.get("A");
        cache.get("C");

        // The window holds the last three request events.
        WorkloadProfile<String> profile = analyzer.getCurrentProfile();

        assertEquals(3, profile.getRequestCount());
        assertEquals(2, profile.getReadCount());
        assertEquals(1, profile.getWriteCount());
        assertEquals(1, profile.getHitCount());
        assertEquals(1, profile.getMissCount());
        assertEquals(1, profile.getInsertCount());
        assertEquals(0, profile.getUpdateCount());
        assertEquals(
                Map.of("C", 2L, "A", 1L),
                profile.getKeyFrequencies());
        assertEquals(1.0 / 3.0, profile.getReuseRate(), 0.0001);
    }

    private void assertProfileIsConsistent(WorkloadProfile<String> profile) {

        assertTrue(profile.getRequestCount() >= 0);
        assertTrue(profile.getReadCount() >= 0);
        assertTrue(profile.getWriteCount() >= 0);
        assertTrue(profile.getHitCount() >= 0);
        assertTrue(profile.getMissCount() >= 0);
        assertTrue(profile.getInsertCount() >= 0);
        assertTrue(profile.getUpdateCount() >= 0);

        assertEquals(
                profile.getRequestCount(),
                profile.getReadCount() + profile.getWriteCount());

        assertEquals(
                profile.getRequestCount(),
                profile.getHitCount()
                        + profile.getMissCount()
                        + profile.getInsertCount()
                        + profile.getUpdateCount());

        long frequencyTotal = 0;

        for (Map.Entry<String, Long> entry : profile.getKeyFrequencies().entrySet()) {
            assertTrue(entry.getValue() > 0);
            frequencyTotal += entry.getValue();
        }

        assertEquals(profile.getRequestCount(), frequencyTotal);
        assertEquals(
                profile.getKeyFrequencies().size(),
                profile.getUniqueKeyCount());
    }

    // Recomputes every statistic from scratch and compares it with the incremental
    // result.
    private void assertProfileMatchesRecount(
            WorkloadProfile<String> profile,
            List<CacheEvent<String>> windowEvents) {

        long reads = 0;
        long writes = 0;
        long hits = 0;
        long misses = 0;
        long inserts = 0;
        long updates = 0;
        Map<String, Long> frequencies = new HashMap<>();

        for (CacheEvent<String> event : windowEvents) {

            if (event.operation() == CacheEvent.Operation.GET) {
                reads++;
            } else {
                writes++;
            }

            switch (event.outcome()) {
                case HIT -> hits++;
                case MISS -> misses++;
                case INSERT -> inserts++;
                case UPDATE -> updates++;
            }

            frequencies.merge(event.key(), 1L, Long::sum);
        }

        assertEquals(windowEvents.size(), profile.getRequestCount());
        assertEquals(reads, profile.getReadCount());
        assertEquals(writes, profile.getWriteCount());
        assertEquals(hits, profile.getHitCount());
        assertEquals(misses, profile.getMissCount());
        assertEquals(inserts, profile.getInsertCount());
        assertEquals(updates, profile.getUpdateCount());
        assertEquals(frequencies, profile.getKeyFrequencies());
    }

    private CacheEvent<String> randomEvent(Random random, String[] keys) {

        String key = keys[random.nextInt(keys.length)];

        return switch (random.nextInt(4)) {
            case 0 -> getHit(key);
            case 1 -> getMiss(key);
            case 2 -> putInsert(key);
            default -> putUpdate(key);
        };
    }

    private CacheEvent<String> getHit(String key) {
        return event(CacheEvent.Operation.GET, key, CacheEvent.Outcome.HIT);
    }

    private CacheEvent<String> getMiss(String key) {
        return event(CacheEvent.Operation.GET, key, CacheEvent.Outcome.MISS);
    }

    private CacheEvent<String> putInsert(String key) {
        return event(CacheEvent.Operation.PUT, key, CacheEvent.Outcome.INSERT);
    }

    private CacheEvent<String> putUpdate(String key) {
        return event(CacheEvent.Operation.PUT, key, CacheEvent.Outcome.UPDATE);
    }

    private CacheEvent<String> event(
            CacheEvent.Operation operation,
            String key,
            CacheEvent.Outcome outcome) {

        return new CacheEvent<>(nextSequence++, operation, key, outcome);
    }
}
