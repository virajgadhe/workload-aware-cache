package io.github.virajgadhe.cachemorph.benchmark;

import io.github.virajgadhe.cachemorph.adaptive.AdaptiveCache;
import io.github.virajgadhe.cachemorph.cache.CacheEngine;
import io.github.virajgadhe.cachemorph.cache.FifoPolicy;
import io.github.virajgadhe.cachemorph.cache.LfuPolicy;
import io.github.virajgadhe.cachemorph.cache.LruPolicy;
import io.github.virajgadhe.cachemorph.cache.ReplacementPolicy;
import io.github.virajgadhe.cachemorph.performance.PerformanceAnalyzer;
import io.github.virajgadhe.cachemorph.performance.PerformanceReport;

import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

public final class PolicyBenchmarkRunner<K, V> {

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

        Map<PolicyBenchmarkResult.Strategy, PolicyBenchmarkResult> results = new EnumMap<>(
                PolicyBenchmarkResult.Strategy.class);

        results.put(
                PolicyBenchmarkResult.Strategy.FIFO,
                runFixedPolicy(
                        trace,
                        PolicyBenchmarkResult.Strategy.FIFO,
                        new FifoPolicy<>()));

        results.put(
                PolicyBenchmarkResult.Strategy.LRU,
                runFixedPolicy(
                        trace,
                        PolicyBenchmarkResult.Strategy.LRU,
                        new LruPolicy<>()));

        results.put(
                PolicyBenchmarkResult.Strategy.LFU,
                runFixedPolicy(
                        trace,
                        PolicyBenchmarkResult.Strategy.LFU,
                        new LfuPolicy<>()));

        results.put(
                PolicyBenchmarkResult.Strategy.ADAPTIVE,
                runAdaptivePolicy(trace));

        return Collections.unmodifiableMap(results);
    }

    private PolicyBenchmarkResult runFixedPolicy(
            List<CacheOperation<K, V>> trace,
            PolicyBenchmarkResult.Strategy strategy,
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

        long totalExecutionTimeNanos = System.nanoTime() - startNanos;

        PerformanceReport report = performanceAnalyzer.getCurrentReport();

        return new PolicyBenchmarkResult(
                strategy,
                cache.getActivePolicyType(),
                report,
                totalExecutionTimeNanos);
    }

    private PolicyBenchmarkResult runAdaptivePolicy(
            List<CacheOperation<K, V>> trace) {

        AdaptiveCache<K, V> cache = new AdaptiveCache<>(
                cacheCapacity,
                windowCapacity,
                new FifoPolicy<>());

        long startNanos = System.nanoTime();

        replay(trace, cache::get, cache::put);

        long totalExecutionTimeNanos = System.nanoTime() - startNanos;

        PerformanceReport report = cache.getPerformanceReport();

        return new PolicyBenchmarkResult(
                PolicyBenchmarkResult.Strategy.ADAPTIVE,
                cache.getActivePolicyType(),
                report,
                totalExecutionTimeNanos);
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
}
