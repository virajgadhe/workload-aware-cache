package io.github.virajgadhe.cachemorph.benchmark;

import io.github.virajgadhe.cachemorph.cache.ReplacementPolicyType;
import io.github.virajgadhe.cachemorph.performance.PerformanceReport;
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

        PolicyBenchmarkRunner<String, Integer> runner = new PolicyBenchmarkRunner<>(2, 3);

        Map<PolicyBenchmarkResult.Strategy, PolicyBenchmarkResult> results = runner.benchmark(trace);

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

            long executionTimeNanos = result.getTotalExecutionTimeNanos();

            assertTrue(executionTimeNanos >= 0);

            double expectedThroughput = executionTimeNanos == 0
                    ? 0.0
                    : (double) trace.size() * 1_000_000_000.0
                            / executionTimeNanos;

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
    void adaptivePolicySwitchesOnlyAfterThreeConsecutiveEvaluations() {

        PolicyBenchmarkRunner<String, Integer> runner = new PolicyBenchmarkRunner<>(2, 3);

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

        List<CacheOperation<String, Integer>> fiveOperations = List.of(
                CacheOperation.put("hot", 1),
                CacheOperation.get("hot"),
                CacheOperation.get("hot"),
                CacheOperation.get("hot"),
                CacheOperation.get("hot"));

        PolicyBenchmarkResult afterThirdEvaluation = runner
                .benchmark(fiveOperations)
                .get(PolicyBenchmarkResult.Strategy.ADAPTIVE);

        assertEquals(
                1,
                afterThirdEvaluation.getPerformanceReport()
                        .getSuccessfulSwitchCount());

        assertEquals(
                ReplacementPolicyType.LFU,
                afterThirdEvaluation.getFinalPolicyType());

        assertEquals(
                0,
                afterThirdEvaluation.getPerformanceReport()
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

        PolicyBenchmarkRunner<String, Integer> runner = new PolicyBenchmarkRunner<>(2, 3);

        Map<PolicyBenchmarkResult.Strategy, PolicyBenchmarkResult> firstRun = runner.benchmark(trace);

        Map<PolicyBenchmarkResult.Strategy, PolicyBenchmarkResult> secondRun = runner.benchmark(trace);

        for (PolicyBenchmarkResult.Strategy strategy : PolicyBenchmarkResult.Strategy.values()) {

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

        PolicyBenchmarkRunner<String, Integer> runner = new PolicyBenchmarkRunner<>(2, 3);

        Map<PolicyBenchmarkResult.Strategy, PolicyBenchmarkResult> results = runner.benchmark(List.of());

        for (PolicyBenchmarkResult result : results.values()) {

            assertEquals(
                    0,
                    result.getPerformanceReport().getRequestCount());

            assertTrue(result.getTotalExecutionTimeNanos() >= 0);

            assertEquals(
                    0.0,
                    result.getThroughputOperationsPerSecond());
        }
    }
}
