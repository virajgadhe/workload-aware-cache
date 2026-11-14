package io.github.virajgadhe.cachemorph.benchmark;

import io.github.virajgadhe.cachemorph.performance.PerformanceReport;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Exports results from all four cache replacement strategies.
 */
public final class BenchmarkResultsJsonExporter {

    private static final int SCHEMA_VERSION = 1;
    private static final int WARMUP_ROUNDS = PolicyBenchmarkRunner.WARMUP_ROUNDS;
    private static final int MEASUREMENT_ROUNDS = PolicyBenchmarkRunner.MEASUREMENT_ROUNDS;

    private final ObjectMapper objectMapper;

    public BenchmarkResultsJsonExporter() {
        this.objectMapper = new ObjectMapper();
    }

    public String toJson(
            Map<PolicyBenchmarkResult.Strategy, PolicyBenchmarkResult> results,
            int cacheCapacity) {

        Objects.requireNonNull(results, "Benchmark results cannot be null");

        if (cacheCapacity <= 0) {
            throw new IllegalArgumentException(
                    "Cache capacity must be greater than zero");
        }

        ExportDocument document = createDocument(results, cacheCapacity);

        return objectMapper.writeValueAsString(document);
    }

    public void writeTo(
            Path path,
            Map<PolicyBenchmarkResult.Strategy, PolicyBenchmarkResult> results,
            int cacheCapacity) throws IOException {

        Objects.requireNonNull(path, "Output path cannot be null");

        String json = toJson(results, cacheCapacity);

        Files.writeString(path, json, StandardCharsets.UTF_8);
    }

    private ExportDocument createDocument(
            Map<PolicyBenchmarkResult.Strategy, PolicyBenchmarkResult> results,
            int cacheCapacity) {

        if (results.size() != PolicyBenchmarkResult.Strategy.values().length) {
            throw new IllegalArgumentException(
                    "Benchmark results must contain all four strategies");
        }

        List<StrategyMetrics> strategies = new ArrayList<>();
        Long traceRequestCount = null;

        for (PolicyBenchmarkResult.Strategy strategy
                : PolicyBenchmarkResult.Strategy.values()) {

            PolicyBenchmarkResult result = Objects.requireNonNull(
                    results.get(strategy),
                    "Missing benchmark result for " + strategy);

            if (result.getStrategy() != strategy) {
                throw new IllegalArgumentException(
                        "Benchmark result strategy does not match its map key");
            }

            PerformanceReport report = result.getPerformanceReport();

            if (traceRequestCount == null) {
                traceRequestCount = report.getRequestCount();
            } else if (traceRequestCount != report.getRequestCount()) {
                throw new IllegalArgumentException(
                        "All strategies must process the same trace length");
            }

            strategies.add(createStrategyMetrics(result));
        }

        return new ExportDocument(
                SCHEMA_VERSION,
                new BenchmarkMetadata(
                        cacheCapacity,
                        traceRequestCount,
                        "EMPTY",
                        true,
                        WARMUP_ROUNDS,
                        MEASUREMENT_ROUNDS),
                strategies);
    }

    private StrategyMetrics createStrategyMetrics(
            PolicyBenchmarkResult result) {

        PerformanceReport report = result.getPerformanceReport();

        RequestMetrics requestMetrics = new RequestMetrics(
                report.getRequestCount(),
                report.getHitCount(),
                report.getMissCount(),
                report.getHitRatio(),
                report.getEvictionCount(),
                new ProcessingTimeMetrics(
                        report.getTotalRequestProcessingNanos(),
                        report.getAverageRequestProcessingNanos(),
                        report.getMinimumRequestProcessingNanos(),
                        report.getMaximumRequestProcessingNanos()));

        PolicySwitchMetrics switchMetrics = new PolicySwitchMetrics(
                report.getSuccessfulSwitchCount(),
                report.getFailedSwitchCount(),
                new SwitchingOverheadMetrics(
                        report.getTotalSuccessfulSwitchingOverheadNanos(),
                        report.getAverageSuccessfulSwitchingOverheadNanos()),
                new SwitchingOverheadMetrics(
                        report.getTotalFailedSwitchingOverheadNanos(),
                        calculateAverage(
                                report.getTotalFailedSwitchingOverheadNanos(),
                                report.getFailedSwitchCount())));

        BenchmarkTimingSummary timing = result.getTimingSummary();

        TimingMetrics timingMetrics = new TimingMetrics(
                timing.getSampleCount(),
                timing.getExecutionTimeSamplesNanos(),
                timing.getMeanExecutionTimeNanos(),
                timing.getMedianExecutionTimeNanos(),
                timing.getMinimumExecutionTimeNanos(),
                timing.getMaximumExecutionTimeNanos(),
                result.getThroughputOperationsPerSecond());

        return new StrategyMetrics(
                result.getStrategy(),
                result.getFinalPolicyType(),
                requestMetrics,
                switchMetrics,
                timingMetrics);
    }

    private double calculateAverage(long total, long count) {
        return count == 0 ? 0.0 : (double) total / count;
    }

    private record ExportDocument(
            int schemaVersion,
            BenchmarkMetadata metadata,
            List<StrategyMetrics> strategies) {
    }

    private record BenchmarkMetadata(
            int cacheCapacity,
            long traceRequestCount,
            String initialCacheState,
            boolean identicalTraceForAllStrategies,
            int warmupRounds,
            int measurementRounds) {
    }

    private record StrategyMetrics(
            PolicyBenchmarkResult.Strategy strategy,
            io.github.virajgadhe.cachemorph.cache.ReplacementPolicyType finalPolicyType,
            RequestMetrics requestMetrics,
            PolicySwitchMetrics policySwitchMetrics,
            TimingMetrics timing) {
    }

    private record RequestMetrics(
            long requestCount,
            long hitCount,
            long missCount,
            double readHitRatio,
            long evictionCount,
            ProcessingTimeMetrics processingTimeNanos) {
    }

    private record ProcessingTimeMetrics(
            long total,
            double average,
            long minimum,
            long maximum) {
    }

    private record PolicySwitchMetrics(
            long successfulSwitchCount,
            long failedSwitchCount,
            SwitchingOverheadMetrics successfulSwitchingOverheadNanos,
            SwitchingOverheadMetrics failedSwitchingOverheadNanos) {
    }

    private record SwitchingOverheadMetrics(
            long total,
            double average) {
    }

    private record TimingMetrics(
            int sampleCount,
            List<Long> executionTimeSamplesNanos,
            double meanExecutionTimeNanos,
            double medianExecutionTimeNanos,
            long minimumExecutionTimeNanos,
            long maximumExecutionTimeNanos,
            double throughputOperationsPerSecond) {
    }
}
