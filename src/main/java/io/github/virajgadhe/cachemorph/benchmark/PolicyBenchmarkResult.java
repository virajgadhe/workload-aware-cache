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

    public PolicyBenchmarkResult(
            Strategy strategy,
            ReplacementPolicyType finalPolicyType,
            PerformanceReport performanceReport) {

        this.strategy = Objects.requireNonNull(
                strategy,
                "Benchmark strategy cannot be null");

        this.finalPolicyType = Objects.requireNonNull(
                finalPolicyType,
                "Final policy type cannot be null");

        this.performanceReport = Objects.requireNonNull(
                performanceReport,
                "Performance report cannot be null");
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
}
