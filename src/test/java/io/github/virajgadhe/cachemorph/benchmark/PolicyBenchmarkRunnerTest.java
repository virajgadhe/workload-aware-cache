package io.github.virajgadhe.cachemorph.benchmark;

import io.github.virajgadhe.cachemorph.cache.ReplacementPolicyType;
import io.github.virajgadhe.cachemorph.performance.PerformanceReport;
import io.github.virajgadhe.cachemorph.product.Product;
import io.github.virajgadhe.cachemorph.product.ProductCatalog;
import io.github.virajgadhe.cachemorph.product.ProductWorkloadGenerator;
import org.junit.jupiter.api.Test;

import java.util.EnumSet;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PolicyBenchmarkRunnerTest {

    @Test
    void benchmarksAllStrategiesUsingTheSameTrace() {

        List<CacheOperation<String, Integer>> trace = List.of(
                CacheOperation.put("A", 1),
                CacheOperation.put("B", 2),
                CacheOperation.get("A"),
                CacheOperation.get("missing"),
                CacheOperation.put("C", 3),
                CacheOperation.get("C"));

        PolicyBenchmarkRunner<String, Integer> runner =
                new PolicyBenchmarkRunner<>(2, 3);

        Map<PolicyBenchmarkResult.Strategy, PolicyBenchmarkResult> results =
                runner.benchmark(trace);

        assertEquals(
                EnumSet.allOf(PolicyBenchmarkResult.Strategy.class),
                results.keySet());

        for (PolicyBenchmarkResult result : results.values()) {

            PerformanceReport report = result.getPerformanceReport();

            assertEquals(trace.size(), report.getRequestCount());
            assertEquals(2, report.getHitCount());
            assertEquals(1, report.getMissCount());
            assertEquals(2.0 / 3.0, report.getHitRatio(), 0.000001);
            assertEquals(1, report.getEvictionCount());
            assertEquals(0, report.getFailedSwitchCount());

            BenchmarkTimingSummary timing = result.getTimingSummary();

            assertEquals(7, timing.getSampleCount());
            assertEquals(7, timing.getExecutionTimeSamplesNanos().size());

            assertTrue(
                    timing.getExecutionTimeSamplesNanos()
                            .stream()
                            .allMatch(sample -> sample >= 0));

            assertTrue(
                    timing.getMinimumExecutionTimeNanos()
                            <= timing.getMedianExecutionTimeNanos());

            assertTrue(
                    timing.getMedianExecutionTimeNanos()
                            <= timing.getMaximumExecutionTimeNanos());

            double expectedThroughput =
                    result.getMedianExecutionTimeNanos() == 0.0
                            ? 0.0
                            : trace.size() * 1_000_000_000.0
                                    / result.getMedianExecutionTimeNanos();

            assertEquals(
                    expectedThroughput,
                    result.getThroughputOperationsPerSecond(),
                    0.000001);

            assertTrue(
                    Double.isFinite(
                            result.getThroughputOperationsPerSecond()));
        }

        assertEquals(
                0,
                results.get(PolicyBenchmarkResult.Strategy.FIFO)
                        .getPerformanceReport()
                        .getSuccessfulSwitchCount());

        assertEquals(
                0,
                results.get(PolicyBenchmarkResult.Strategy.LRU)
                        .getPerformanceReport()
                        .getSuccessfulSwitchCount());

        assertEquals(
                0,
                results.get(PolicyBenchmarkResult.Strategy.LFU)
                        .getPerformanceReport()
                        .getSuccessfulSwitchCount());

        assertTrue(
                results.get(PolicyBenchmarkResult.Strategy.ADAPTIVE)
                        .getPerformanceReport()
                        .getLatestWorkloadProfile()
                        .isPresent());

        assertThrows(
                UnsupportedOperationException.class,
                results::clear);
    }

    @Test
    void adaptivePolicySwitchesOnlyAfterIndependentObservations() {

        PolicyBenchmarkRunner<String, Integer> runner =
                new PolicyBenchmarkRunner<>(2, 3);

        List<CacheOperation<String, Integer>> fourOperations = List.of(
                CacheOperation.put("hot", 1),
                CacheOperation.get("hot"),
                CacheOperation.get("hot"),
                CacheOperation.get("hot"));

        PolicyBenchmarkResult beforeThirdEvaluation = runner
                .benchmark(fourOperations)
                .get(PolicyBenchmarkResult.Strategy.ADAPTIVE);

        assertEquals(
                0,
                beforeThirdEvaluation.getPerformanceReport()
                        .getSuccessfulSwitchCount());

        assertEquals(
                ReplacementPolicyType.FIFO,
                beforeThirdEvaluation.getFinalPolicyType());

        List<CacheOperation<String, Integer>> sixOperations = List.of(
                CacheOperation.put("hot", 1),
                CacheOperation.get("hot"),
                CacheOperation.get("hot"),
                CacheOperation.get("hot"),
                CacheOperation.get("hot"),
                CacheOperation.get("hot"));

        PolicyBenchmarkResult afterSecondEvaluation = runner
                .benchmark(sixOperations)
                .get(PolicyBenchmarkResult.Strategy.ADAPTIVE);

        assertEquals(
                1,
                afterSecondEvaluation.getPerformanceReport()
                        .getSuccessfulSwitchCount());

        assertEquals(
                ReplacementPolicyType.LFU,
                afterSecondEvaluation.getFinalPolicyType());

        assertEquals(
                0,
                afterSecondEvaluation.getPerformanceReport()
                        .getFailedSwitchCount());
    }

    @Test
    void repeatedRunsProduceTheSameCorrectnessMetrics() {

        List<CacheOperation<String, Integer>> trace = List.of(
                CacheOperation.put("A", 1),
                CacheOperation.put("B", 2),
                CacheOperation.get("A"),
                CacheOperation.put("C", 3),
                CacheOperation.get("B"),
                CacheOperation.get("C"));

        PolicyBenchmarkRunner<String, Integer> runner =
                new PolicyBenchmarkRunner<>(2, 3);

        Map<PolicyBenchmarkResult.Strategy, PolicyBenchmarkResult> firstRun =
                runner.benchmark(trace);

        Map<PolicyBenchmarkResult.Strategy, PolicyBenchmarkResult> secondRun =
                runner.benchmark(trace);

        for (PolicyBenchmarkResult.Strategy strategy
                : PolicyBenchmarkResult.Strategy.values()) {

            PolicyBenchmarkResult first = firstRun.get(strategy);
            PolicyBenchmarkResult second = secondRun.get(strategy);

            PerformanceReport firstReport = first.getPerformanceReport();
            PerformanceReport secondReport = second.getPerformanceReport();

            assertEquals(first.getFinalPolicyType(), second.getFinalPolicyType());
            assertEquals(firstReport.getRequestCount(), secondReport.getRequestCount());
            assertEquals(firstReport.getHitCount(), secondReport.getHitCount());
            assertEquals(firstReport.getMissCount(), secondReport.getMissCount());
            assertEquals(firstReport.getEvictionCount(), secondReport.getEvictionCount());

            assertEquals(
                    firstReport.getSuccessfulSwitchCount(),
                    secondReport.getSuccessfulSwitchCount());

            assertEquals(
                    firstReport.getFailedSwitchCount(),
                    secondReport.getFailedSwitchCount());

            assertEquals(7, first.getTimingSummary().getSampleCount());
            assertEquals(7, second.getTimingSummary().getSampleCount());
        }
    }

    @Test
    void independentGeneratedWorkloadsCreateEvictionPressureWhereIntended() {

        ProductCatalog catalog = ProductCatalog.standard();

        ProductWorkloadGenerator generator =
                new ProductWorkloadGenerator(catalog, 20261113L);

        PolicyBenchmarkRunner<String, Product> runner =
                new PolicyBenchmarkRunner<>(16, 20);

        Map<PolicyBenchmarkResult.Strategy, PolicyBenchmarkResult> hotSetResults =
                runner.benchmark(generator.repeatedHotSet(160, 4));

        for (PolicyBenchmarkResult result : hotSetResults.values()) {
            assertEquals(
                    0,
                    result.getPerformanceReport().getEvictionCount());
        }

        Map<PolicyBenchmarkResult.Strategy, PolicyBenchmarkResult> skewedResults =
                runner.benchmark(generator.highlySkewed(160, 4, 0.80));

        for (PolicyBenchmarkResult result : skewedResults.values()) {
            assertTrue(
                    result.getPerformanceReport().getEvictionCount() > 0);
        }

        Map<PolicyBenchmarkResult.Strategy, PolicyBenchmarkResult> scanResults =
                runner.benchmark(generator.sequentialScan(96));

        for (PolicyBenchmarkResult result : scanResults.values()) {
            assertTrue(
                    result.getPerformanceReport().getEvictionCount() > 0);
        }
    }

    @Test
    void rejectsInvalidBenchmarkConfiguration() {

        assertThrows(
                IllegalArgumentException.class,
                () -> new PolicyBenchmarkRunner<String, Integer>(0, 3));

        assertThrows(
                IllegalArgumentException.class,
                () -> new PolicyBenchmarkRunner<String, Integer>(3, 0));
    }

    @Test
    void acceptsAnEmptyTrace() {

        PolicyBenchmarkRunner<String, Integer> runner =
                new PolicyBenchmarkRunner<>(2, 3);

        Map<PolicyBenchmarkResult.Strategy, PolicyBenchmarkResult> results =
                runner.benchmark(List.of());

        for (PolicyBenchmarkResult result : results.values()) {

            assertEquals(
                    0,
                    result.getPerformanceReport().getRequestCount());

            assertEquals(7, result.getTimingSummary().getSampleCount());

            assertEquals(
                    0.0,
                    result.getThroughputOperationsPerSecond());
        }
    }
}
