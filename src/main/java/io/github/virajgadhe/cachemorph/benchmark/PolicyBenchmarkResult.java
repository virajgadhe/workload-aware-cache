package io.github.virajgadhe.cachemorph.benchmark;

import io.github.virajgadhe.cachemorph.cache.ReplacementPolicyType;
import io.github.virajgadhe.cachemorph.performance.PerformanceReport;

import java.util.Objects;

public final class PolicyBenchmarkResult {

    public enum Strategy {
        FIFO,
        LRU,
        LFU,
        ADAPTIVE
    }

    private final Strategy strategy;
    private final ReplacementPolicyType finalPolicyType;
    private final PerformanceReport performanceReport;
    private final long totalExecutionTimeNanos;

    public PolicyBenchmarkResult(
            Strategy strategy,
            ReplacementPolicyType finalPolicyType,
            PerformanceReport performanceReport,
            long totalExecutionTimeNanos) {

        this.strategy = Objects.requireNonNull(
                strategy,
                "Benchmark strategy cannot be null");

        this.finalPolicyType = Objects.requireNonNull(
                finalPolicyType,
                "Final policy type cannot be null");

        this.performanceReport = Objects.requireNonNull(
                performanceReport,
                "Performance report cannot be null");

        if (totalExecutionTimeNanos < 0) {
            throw new IllegalArgumentException(
                    "Total execution time cannot be negative");
        }

        this.totalExecutionTimeNanos = totalExecutionTimeNanos;
    }

    public Strategy getStrategy() {
        return strategy;
    }

    public ReplacementPolicyType getFinalPolicyType() {
        return finalPolicyType;
    }

    public PerformanceReport getPerformanceReport() {
        return performanceReport;
    }

    public long getTotalExecutionTimeNanos() {
        return totalExecutionTimeNanos;
    }

    public double getThroughputOperationsPerSecond() {

        long requestCount = performanceReport.getRequestCount();

        if (requestCount == 0 || totalExecutionTimeNanos == 0) {
            return 0.0;
        }

        return (double) requestCount * 1_000_000_000.0
                / totalExecutionTimeNanos;
    }
}
