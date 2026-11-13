package io.github.virajgadhe.cachemorph.benchmark;

import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

public final class WorkloadCatalog {

    public enum WorkloadType {
        UNIFORM_ACCESS,
        HOT_KEY_ACCESS,
        SEQUENTIAL_ACCESS,
        PHASE_CHANGING_ACCESS,
        DISTINCT_INSERTS,
        COLD_MISSES
    }

    private WorkloadCatalog() {
    }

    public static Map<WorkloadType, List<CacheOperation<String, Integer>>>
            createStandardCatalog(
                    int operationCount,
                    int keySpaceSize,
                    int hotKeyCount,
                    double hotKeyProbability,
                    long seed) {

        EnumMap<WorkloadType, List<CacheOperation<String, Integer>>> catalog =
                new EnumMap<>(WorkloadType.class);

        catalog.put(
                WorkloadType.UNIFORM_ACCESS,
                WorkloadGenerator.uniformAccess(
                        operationCount,
                        keySpaceSize,
                        seed));

        catalog.put(
                WorkloadType.HOT_KEY_ACCESS,
                WorkloadGenerator.hotKeyAccess(
                        operationCount,
                        keySpaceSize,
                        hotKeyCount,
                        hotKeyProbability,
                        seed + 1));

        catalog.put(
                WorkloadType.SEQUENTIAL_ACCESS,
                WorkloadGenerator.sequentialAccess(
                        operationCount,
                        keySpaceSize));

        catalog.put(
                WorkloadType.PHASE_CHANGING_ACCESS,
                WorkloadGenerator.phaseChangingAccess(
                        operationCount,
                        keySpaceSize,
                        hotKeyProbability,
                        seed + 2));

        catalog.put(
                WorkloadType.DISTINCT_INSERTS,
                WorkloadGenerator.distinctInserts(operationCount));

        catalog.put(
                WorkloadType.COLD_MISSES,
                WorkloadGenerator.coldMisses(operationCount));

        return Collections.unmodifiableMap(catalog);
    }
}
