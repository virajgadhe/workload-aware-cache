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
    private final BenchmarkTimingSummary timingSummary;

    public PolicyBenchmarkResult(
            Strategy strategy,
            ReplacementPolicyType finalPolicyType,
            PerformanceReport performanceReport,
            BenchmarkTimingSummary timingSummary) {

        this.strategy = Objects.requireNonNull(strategy);
        this.finalPolicyType = Objects.requireNonNull(finalPolicyType);
        this.performanceReport = Objects.requireNonNull(performanceReport);
        this.timingSummary = Objects.requireNonNull(timingSummary);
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

    public BenchmarkTimingSummary getTimingSummary() {
        return timingSummary;
    }

    public double getMeanExecutionTimeNanos() {
        return timingSummary.getMeanExecutionTimeNanos();
    }

    public double getMedianExecutionTimeNanos() {
        return timingSummary.getMedianExecutionTimeNanos();
    }

    public long getMinimumExecutionTimeNanos() {
        return timingSummary.getMinimumExecutionTimeNanos();
    }

    public long getMaximumExecutionTimeNanos() {
        return timingSummary.getMaximumExecutionTimeNanos();
    }

    public double getThroughputOperationsPerSecond() {

        double medianExecutionTimeNanos =
                timingSummary.getMedianExecutionTimeNanos();

        if (performanceReport.getRequestCount() == 0
                || medianExecutionTimeNanos == 0.0) {
            return 0.0;
        }

        return performanceReport.getRequestCount()
                * 1_000_000_000.0
                / medianExecutionTimeNanos;
    }
}
