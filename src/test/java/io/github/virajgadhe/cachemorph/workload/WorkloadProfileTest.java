package io.github.virajgadhe.cachemorph.workload;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class WorkloadProfileTest {

    @Test
    void exposesAllProvidedValues() {
        WorkloadProfile<String> profile = new WorkloadProfile<>(
                5, 3, 2, 2, 1, 1, 1,
                Map.of("A", 3L, "B", 2L));

        assertEquals(5, profile.getRequestCount());
        assertEquals(3, profile.getReadCount());
        assertEquals(2, profile.getWriteCount());
        assertEquals(2, profile.getHitCount());
        assertEquals(1, profile.getMissCount());
        assertEquals(1, profile.getInsertCount());
        assertEquals(1, profile.getUpdateCount());
        assertEquals(Map.of("A", 3L, "B", 2L), profile.getKeyFrequencies());
    }

    @Test
    void uniqueKeyCountIsNumberOfDistinctKeys() {
        WorkloadProfile<String> profile = new WorkloadProfile<>(
                5, 5, 0, 5, 0, 0, 0,
                Map.of("A", 3L, "B", 1L, "C", 1L));

        assertEquals(3, profile.getUniqueKeyCount());
    }

    @Test
    void reuseRateIsRequestsBeyondFirstOccurrenceOverRequests() {
        WorkloadProfile<String> profile = new WorkloadProfile<>(
                4, 4, 0, 4, 0, 0, 0,
                Map.of("A", 3L, "B", 1L));

        assertEquals(0.5, profile.getReuseRate(), 0.0001);
    }

    @Test
    void reuseRateIsZeroWhenEveryKeyIsDistinct() {
        WorkloadProfile<String> profile = new WorkloadProfile<>(
                3, 0, 3, 0, 0, 3, 0,
                Map.of("A", 1L, "B", 1L, "C", 1L));

        assertEquals(0.0, profile.getReuseRate(), 0.0001);
    }

    @Test
    void reuseRateIsZeroWhenThereAreNoRequests() {
        WorkloadProfile<String> profile = new WorkloadProfile<>(
                0, 0, 0, 0, 0, 0, 0, Map.of());

        assertEquals(0.0, profile.getReuseRate());
        assertEquals(0, profile.getUniqueKeyCount());
    }

    @Test
    void copiesKeyFrequenciesDefensively() {
        Map<String, Long> source = new HashMap<>();
        source.put("A", 2L);

        WorkloadProfile<String> profile = new WorkloadProfile<>(
                2, 2, 0, 2, 0, 0, 0, source);

        source.put("B", 5L);
        source.put("A", 99L);

        assertEquals(Map.of("A", 2L), profile.getKeyFrequencies());
    }

    @Test
    void keyFrequenciesAreUnmodifiable() {
        WorkloadProfile<String> profile = new WorkloadProfile<>(
                2, 2, 0, 2, 0, 0, 0, Map.of("A", 2L));

        Map<String, Long> frequencies = profile.getKeyFrequencies();

        assertThrows(
                UnsupportedOperationException.class,
                () -> frequencies.put("B", 1L));

        assertThrows(
                UnsupportedOperationException.class,
                () -> frequencies.remove("A"));

        assertThrows(
                UnsupportedOperationException.class,
                frequencies::clear);
    }

    @Test
    void rejectsNullKeyFrequencies() {
        assertThrows(
                NullPointerException.class,
                () -> new WorkloadProfile<String>(
                        0, 0, 0, 0, 0, 0, 0, null));
    }

    @Test
    void rejectsNegativeCounters() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new WorkloadProfile<String>(
                        -1, 0, 0, 0, 0, 0, 0, Map.of()));

        assertThrows(
                IllegalArgumentException.class,
                () -> new WorkloadProfile<String>(
                        1, 2, -1, 1, 0, 0, 0, Map.of("A", 1L)));
    }

    @Test
    void rejectsReadAndWriteCountsThatDoNotMatchRequestCount() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new WorkloadProfile<String>(
                        3, 1, 1, 1, 0, 1, 0,
                        Map.of("A", 3L)));
    }

    @Test
    void rejectsHitAndMissCountsThatDoNotMatchReadCount() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new WorkloadProfile<String>(
                        3, 2, 1, 1, 0, 1, 1,
                        Map.of("A", 3L)));
    }

    @Test
    void rejectsInsertAndUpdateCountsThatDoNotMatchWriteCount() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new WorkloadProfile<String>(
                        3, 2, 1, 2, 0, 0, 0,
                        Map.of("A", 3L)));
    }

    @Test
    void rejectsZeroKeyFrequencies() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new WorkloadProfile<String>(
                        2, 2, 0, 2, 0, 0, 0,
                        Map.of("A", 2L, "B", 0L)));
    }

    @Test
    void rejectsNegativeKeyFrequencies() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new WorkloadProfile<String>(
                        1, 1, 0, 1, 0, 0, 0,
                        Map.of("A", -1L)));
    }

    @Test
    void rejectsKeyFrequenciesThatDoNotMatchRequestCount() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new WorkloadProfile<String>(
                        3, 3, 0, 3, 0, 0, 0,
                        Map.of("A", 2L)));
    }

    @Test
    void rejectsNullKeyInFrequencyMap() {
        Map<String, Long> frequencies = new HashMap<>();
        frequencies.put(null, 1L);

        assertThrows(
                NullPointerException.class,
                () -> new WorkloadProfile<>(
                        1, 1, 0, 1, 0, 0, 0, frequencies));
    }

    @Test
    void rejectsNullFrequencyValue() {
        Map<String, Long> frequencies = new HashMap<>();
        frequencies.put("A", null);

        assertThrows(
                NullPointerException.class,
                () -> new WorkloadProfile<>(
                        1, 1, 0, 1, 0, 0, 0, frequencies));
    }

    @Test
    void rejectsReadOutcomeCountOverflow() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new WorkloadProfile<String>(
                        Long.MAX_VALUE,
                        Long.MAX_VALUE,
                        0,
                        Long.MAX_VALUE,
                        1,
                        0,
                        0,
                        Map.of()));
    }

    @Test
    void rejectsWriteOutcomeCountOverflow() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new WorkloadProfile<String>(
                        Long.MAX_VALUE,
                        0,
                        Long.MAX_VALUE,
                        0,
                        0,
                        Long.MAX_VALUE,
                        1,
                        Map.of()));
    }

    @Test
    void rejectsTotalRequestCountOverflow() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new WorkloadProfile<String>(
                        Long.MAX_VALUE,
                        Long.MAX_VALUE,
                        1,
                        Long.MAX_VALUE,
                        0,
                        1,
                        0,
                        Map.of()));
    }

    @Test
    void rejectsKeyFrequencyTotalOverflow() {
        Map<String, Long> frequencies = Map.of(
                "A", Long.MAX_VALUE,
                "B", 1L);

        assertThrows(
                IllegalArgumentException.class,
                () -> new WorkloadProfile<>(
                        Long.MAX_VALUE,
                        Long.MAX_VALUE,
                        0,
                        Long.MAX_VALUE,
                        0,
                        0,
                        0,
                        frequencies));
    }
}
