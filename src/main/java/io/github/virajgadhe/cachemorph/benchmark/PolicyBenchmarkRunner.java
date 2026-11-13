package io.github.virajgadhe.cachemorph.benchmark;

import io.github.virajgadhe.cachemorph.adaptive.AdaptiveCache;
import io.github.virajgadhe.cachemorph.cache.CacheEngine;
import io.github.virajgadhe.cachemorph.cache.FifoPolicy;
import io.github.virajgadhe.cachemorph.cache.LfuPolicy;
import io.github.virajgadhe.cachemorph.cache.LruPolicy;
import io.github.virajgadhe.cachemorph.cache.ReplacementPolicy;
import io.github.virajgadhe.cachemorph.cache.ReplacementPolicyType;
import io.github.virajgadhe.cachemorph.performance.PerformanceAnalyzer;
import io.github.virajgadhe.cachemorph.performance.PerformanceReport;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

public final class PolicyBenchmarkRunner<K, V> {

    private static final int WARMUP_ROUNDS = 3;
    private static final int MEASUREMENT_ROUNDS = 7;

    private static final List<PolicyBenchmarkResult.Strategy> STRATEGIES =
            List.of(PolicyBenchmarkResult.Strategy.values());

    private final int cacheCapacity;
    private final int windowCapacity;

    public PolicyBenchmarkRunner(
            int cacheCapacity,
            int windowCapacity) {

        if (cacheCapacity <= 0) {
            throw new IllegalArgumentException(
                    "Cache capacity must be greater than zero");
        }

        if (windowCapacity <= 0) {
            throw new IllegalArgumentException(
                    "Window capacity must be greater than zero");
        }

        this.cacheCapacity = cacheCapacity;
        this.windowCapacity = windowCapacity;
    }

    public Map<PolicyBenchmarkResult.Strategy, PolicyBenchmarkResult> benchmark(
            List<CacheOperation<K, V>> operations) {

        List<CacheOperation<K, V>> trace = List.copyOf(
                Objects.requireNonNull(
                        operations,
                        "Operations cannot be null"));

        // Warm up every strategy using fresh cache instances.
        for (int round = 0; round < WARMUP_ROUNDS; round++) {
            for (PolicyBenchmarkResult.Strategy strategy
                    : strategyOrderForRound(round)) {
                executeStrategy(trace, strategy);
            }
        }

        Map<PolicyBenchmarkResult.Strategy, List<BenchmarkRun>> measuredRuns =
                new EnumMap<>(PolicyBenchmarkResult.Strategy.class);

        for (PolicyBenchmarkResult.Strategy strategy : STRATEGIES) {
            measuredRuns.put(strategy, new ArrayList<>());
        }

        // Collect independent measurements in rotating strategy order.
        for (int round = 0; round < MEASUREMENT_ROUNDS; round++) {
            for (PolicyBenchmarkResult.Strategy strategy
                    : strategyOrderForRound(WARMUP_ROUNDS + round)) {

                measuredRuns.get(strategy).add(
                        executeStrategy(trace, strategy));
            }
        }

        Map<PolicyBenchmarkResult.Strategy, PolicyBenchmarkResult> results =
                new EnumMap<>(PolicyBenchmarkResult.Strategy.class);

        for (PolicyBenchmarkResult.Strategy strategy : STRATEGIES) {

            List<BenchmarkRun> runs = measuredRuns.get(strategy);

            BenchmarkTimingSummary timingSummary =
                    new BenchmarkTimingSummary(
                            runs.stream()
                                    .map(BenchmarkRun::executionTimeNanos)
                                    .toList());

            BenchmarkRun representativeRun =
                    findRepresentativeRun(runs, timingSummary);

            results.put(
                    strategy,
                    new PolicyBenchmarkResult(
                            strategy,
                            representativeRun.finalPolicyType(),
                            representativeRun.performanceReport(),
                            timingSummary));
        }

        return Collections.unmodifiableMap(results);
    }

    private List<PolicyBenchmarkResult.Strategy> strategyOrderForRound(
            int round) {

        int startingIndex = round % STRATEGIES.size();

        List<PolicyBenchmarkResult.Strategy> orderedStrategies =
                new ArrayList<>(STRATEGIES.size());

        for (int offset = 0; offset < STRATEGIES.size(); offset++) {
            int index = (startingIndex + offset) % STRATEGIES.size();
            orderedStrategies.add(STRATEGIES.get(index));
        }

        return orderedStrategies;
    }

    private BenchmarkRun executeStrategy(
            List<CacheOperation<K, V>> trace,
            PolicyBenchmarkResult.Strategy strategy) {

        return switch (strategy) {
            case FIFO -> runFixedPolicy(
                    trace, new FifoPolicy<>());
            case LRU -> runFixedPolicy(
                    trace, new LruPolicy<>());
            case LFU -> runFixedPolicy(
                    trace, new LfuPolicy<>());
            case ADAPTIVE -> runAdaptivePolicy(trace);
        };
    }

    private BenchmarkRun runFixedPolicy(
            List<CacheOperation<K, V>> trace,
            ReplacementPolicy<K, V> policy) {

        PerformanceAnalyzer performanceAnalyzer = new PerformanceAnalyzer();

        CacheEngine<K, V> cache = new CacheEngine<>(
                cacheCapacity,
                policy,
                event -> {
                },
                performanceAnalyzer);

        long startNanos = System.nanoTime();

        replay(trace, cache::get, cache::put);

        long executionTimeNanos = System.nanoTime() - startNanos;

        return new BenchmarkRun(
                cache.getActivePolicyType(),
                performanceAnalyzer.getCurrentReport(),
                executionTimeNanos);
    }

    private BenchmarkRun runAdaptivePolicy(
            List<CacheOperation<K, V>> trace) {

        AdaptiveCache<K, V> cache = new AdaptiveCache<>(
                cacheCapacity,
                windowCapacity,
                new FifoPolicy<>());

        long startNanos = System.nanoTime();

        replay(trace, cache::get, cache::put);

        long executionTimeNanos = System.nanoTime() - startNanos;

        return new BenchmarkRun(
                cache.getActivePolicyType(),
                cache.getPerformanceReport(),
                executionTimeNanos);
    }

    private BenchmarkRun findRepresentativeRun(
            List<BenchmarkRun> runs,
            BenchmarkTimingSummary timingSummary) {

        double medianExecutionTime =
                timingSummary.getMedianExecutionTimeNanos();

        return runs.stream()
                .min((first, second) -> Double.compare(
                        Math.abs(first.executionTimeNanos()
                                - medianExecutionTime),
                        Math.abs(second.executionTimeNanos()
                                - medianExecutionTime)))
                .orElseThrow();
    }

    private static <K, V> void replay(
            List<CacheOperation<K, V>> trace,
            Consumer<K> getOperation,
            BiConsumer<K, V> putOperation) {

        for (CacheOperation<K, V> operation : trace) {

            if (operation.type() == CacheOperation.Type.GET) {
                getOperation.accept(operation.key());
            } else {
                putOperation.accept(
                        operation.key(),
                        operation.value());
            }
        }
    }

    private record BenchmarkRun(
            ReplacementPolicyType finalPolicyType,
            PerformanceReport performanceReport,
            long executionTimeNanos) {
    }
}
