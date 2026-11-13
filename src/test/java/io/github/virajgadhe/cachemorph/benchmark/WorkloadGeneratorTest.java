package io.github.virajgadhe.cachemorph.benchmark;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WorkloadGeneratorTest {

    @Test
    void uniformAccessIsReproducibleForTheSameSeed() {

        List<CacheOperation<String, Integer>> first = WorkloadGenerator.uniformAccess(500, 20, 42L);

        List<CacheOperation<String, Integer>> second = WorkloadGenerator.uniformAccess(500, 20, 42L);

        assertEquals(first, second);
        assertEquals(500, first.size());
    }

    @Test
    void uniformAccessChangesWhenSeedChanges() {

        List<CacheOperation<String, Integer>> first = WorkloadGenerator.uniformAccess(100, 10, 10L);

        List<CacheOperation<String, Integer>> second = WorkloadGenerator.uniformAccess(100, 10, 11L);

        assertNotEquals(first, second);
    }

    @Test
    void hotKeyAccessUsesConfiguredHotKeyProbability() {

        List<CacheOperation<String, Integer>> operations = WorkloadGenerator.hotKeyAccess(
                10_000,
                10,
                2,
                0.80,
                42L);

        long hotKeyAccesses = operations.stream()
                .filter(operation -> operation.key().equals("K0")
                        || operation.key().equals("K1"))
                .count();

        assertTrue(hotKeyAccesses > 7_500);
        assertTrue(hotKeyAccesses < 8_500);
    }

    @Test
    void sequentialAccessCyclesThroughKeysInOrder() {

        List<CacheOperation<String, Integer>> operations = WorkloadGenerator.sequentialAccess(6, 3);

        assertEquals(
                List.of("K0", "K1", "K2", "K0", "K1", "K2"),
                operations.stream()
                        .map(CacheOperation::key)
                        .toList());

        assertEquals(CacheOperation.Type.PUT, operations.get(0).type());
        assertEquals(CacheOperation.Type.PUT, operations.get(1).type());
        assertEquals(CacheOperation.Type.PUT, operations.get(2).type());
        assertEquals(CacheOperation.Type.GET, operations.get(3).type());
        assertEquals(CacheOperation.Type.GET, operations.get(4).type());
        assertEquals(CacheOperation.Type.GET, operations.get(5).type());
    }

    @Test
    void phaseChangingAccessIsReproducible() {

        List<CacheOperation<String, Integer>> first = WorkloadGenerator.phaseChangingAccess(
                90,
                10,
                0.80,
                99L);

        List<CacheOperation<String, Integer>> second = WorkloadGenerator.phaseChangingAccess(
                90,
                10,
                0.80,
                99L);

        assertEquals(first, second);
        assertEquals(90, first.size());
    }

    @Test
    void distinctInsertsCreatesOnlyPutOperations() {

        List<CacheOperation<String, Integer>> operations = WorkloadGenerator.distinctInserts(5);

        assertEquals(5, operations.size());
        assertTrue(operations.stream().allMatch(
                operation -> operation.type() == CacheOperation.Type.PUT));

        assertEquals(
                Set.of("K0", "K1", "K2", "K3", "K4"),
                operations.stream()
                        .map(CacheOperation::key)
                        .collect(java.util.stream.Collectors.toSet()));
    }

    @Test
    void coldMissesCreatesUniqueGetOperations() {

        List<CacheOperation<String, Integer>> operations = WorkloadGenerator.coldMisses(5);

        assertEquals(5, operations.size());
        assertTrue(operations.stream().allMatch(
                operation -> operation.type() == CacheOperation.Type.GET));

        assertEquals(
                5,
                operations.stream()
                        .map(CacheOperation::key)
                        .collect(java.util.stream.Collectors.toSet())
                        .size());

        assertTrue(operations.stream()
                .allMatch(operation -> operation.key().startsWith("M")));
    }

    @Test
    void generatedTraceIsImmutable() {

        List<CacheOperation<String, Integer>> operations = WorkloadGenerator.uniformAccess(10, 3, 7L);

        assertThrows(
                UnsupportedOperationException.class,
                () -> operations.add(CacheOperation.get("K0")));
    }

    @Test
    void rejectsInvalidConfiguration() {

        assertThrows(
                IllegalArgumentException.class,
                () -> WorkloadGenerator.uniformAccess(-1, 5, 1L));

        assertThrows(
                IllegalArgumentException.class,
                () -> WorkloadGenerator.uniformAccess(5, 0, 1L));

        assertThrows(
                IllegalArgumentException.class,
                () -> WorkloadGenerator.hotKeyAccess(
                        10, 5, 5, 0.8, 1L));

        assertThrows(
                IllegalArgumentException.class,
                () -> WorkloadGenerator.hotKeyAccess(
                        10, 5, 2, Double.NaN, 1L));

        assertThrows(
                IllegalArgumentException.class,
                () -> WorkloadGenerator.hotKeyAccess(
                        10, 5, 2, 1.1, 1L));

        assertThrows(
                IllegalArgumentException.class,
                () -> WorkloadGenerator.phaseChangingAccess(
                        2, 5, 0.8, 1L));

        assertThrows(
                IllegalArgumentException.class,
                () -> WorkloadGenerator.phaseChangingAccess(
                        10, 1, 0.8, 1L));
    }

    @Test
    void phaseChangingAccessContainsHotKeyAndSequentialPhases() {

        List<CacheOperation<String, Integer>> operations = WorkloadGenerator.phaseChangingAccess(
                90, 10, 1.0, 99L);

        // Second phase should repeatedly access K0.
        for (int i = 30; i < 60; i++) {
            assertEquals("K0", operations.get(i).key());
        }

        // Third phase should cycle through the key space.
        for (int i = 60; i < 90; i++) {
            assertEquals(
                    "K" + ((i - 60) % 10),
                    operations.get(i).key());
        }
    }

    @Test
    void generatedAccessPutsOnlyOnFirstUseOfEachKey() {

        List<CacheOperation<String, Integer>> operations = WorkloadGenerator.uniformAccess(200, 10, 42L);

        Set<String> seenKeys = new java.util.HashSet<>();

        for (CacheOperation<String, Integer> operation : operations) {

            if (seenKeys.add(operation.key())) {
                assertEquals(CacheOperation.Type.PUT, operation.type());
            } else {
                assertEquals(CacheOperation.Type.GET, operation.type());
            }
        }
    }
}
