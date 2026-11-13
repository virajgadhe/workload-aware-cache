package io.github.virajgadhe.cachemorph.benchmark;

import org.junit.jupiter.api.Test;

import java.util.EnumSet;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WorkloadCatalogTest {

    @Test
    void createsAllStandardWorkloadTypes() {

        Map<WorkloadCatalog.WorkloadType, List<CacheOperation<String, Integer>>>
                catalog = createCatalog();

        assertEquals(
                EnumSet.allOf(WorkloadCatalog.WorkloadType.class),
                catalog.keySet());

        for (List<CacheOperation<String, Integer>> trace
                : catalog.values()) {
            assertEquals(90, trace.size());
        }
    }

    @Test
    void sameConfigurationAndSeedProduceSameCatalogue() {

        Map<WorkloadCatalog.WorkloadType, List<CacheOperation<String, Integer>>>
                first = createCatalog();

        Map<WorkloadCatalog.WorkloadType, List<CacheOperation<String, Integer>>>
                second = createCatalog();

        assertEquals(first, second);
    }

    @Test
    void returnedCatalogueAndTracesAreImmutable() {

        Map<WorkloadCatalog.WorkloadType, List<CacheOperation<String, Integer>>>
                catalog = createCatalog();

        assertThrows(
                UnsupportedOperationException.class,
                catalog::clear);

        assertThrows(
                UnsupportedOperationException.class,
                () -> catalog.get(
                        WorkloadCatalog.WorkloadType.UNIFORM_ACCESS)
                        .add(CacheOperation.get("K0")));
    }

    @Test
    void everyCatalogueTraceCanBePassedToTheBenchmarkRunner() {

        Map<WorkloadCatalog.WorkloadType, List<CacheOperation<String, Integer>>>
                catalog = createCatalog();

        PolicyBenchmarkRunner<String, Integer> runner =
                new PolicyBenchmarkRunner<>(8, 10);

        for (List<CacheOperation<String, Integer>> trace
                : catalog.values()) {

            Map<PolicyBenchmarkResult.Strategy, PolicyBenchmarkResult> results =
                    runner.benchmark(trace);

            assertEquals(
                    4,
                    results.size());

            for (PolicyBenchmarkResult result : results.values()) {
                assertEquals(
                        trace.size(),
                        result.getPerformanceReport().getRequestCount());
            }
        }
    }

    @Test
    void rejectsConfigurationThatCannotGenerateEveryWorkload() {

        assertThrows(
                IllegalArgumentException.class,
                () -> WorkloadCatalog.createStandardCatalog(
                        2, 10, 2, 0.80, 42L));

        assertThrows(
                IllegalArgumentException.class,
                () -> WorkloadCatalog.createStandardCatalog(
                        90, 1, 1, 0.80, 42L));

        assertThrows(
                IllegalArgumentException.class,
                () -> WorkloadCatalog.createStandardCatalog(
                        90, 10, 10, 0.80, 42L));
    }

    private static Map<WorkloadCatalog.WorkloadType,
            List<CacheOperation<String, Integer>>> createCatalog() {

        return WorkloadCatalog.createStandardCatalog(
                90,
                10,
                2,
                0.80,
                42L);
    }
}
