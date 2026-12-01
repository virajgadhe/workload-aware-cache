package io.github.virajgadhe.cachemorph.adaptive;

import io.github.virajgadhe.cachemorph.cache.CacheEngine;
import io.github.virajgadhe.cachemorph.cache.CacheEvent;
import io.github.virajgadhe.cachemorph.cache.CacheEntrySnapshot;
import io.github.virajgadhe.cachemorph.cache.CacheEvictionRecord;
import io.github.virajgadhe.cachemorph.cache.ReplacementPolicy;
import io.github.virajgadhe.cachemorph.cache.ReplacementPolicyType;
import io.github.virajgadhe.cachemorph.performance.PerformanceAnalyzer;
import io.github.virajgadhe.cachemorph.performance.PerformanceReport;
import io.github.virajgadhe.cachemorph.workload.WorkloadAnalyzer;
import io.github.virajgadhe.cachemorph.workload.WorkloadClassification;
import io.github.virajgadhe.cachemorph.workload.WorkloadClassifier;
import io.github.virajgadhe.cachemorph.workload.WorkloadProfile;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;

public final class AdaptiveCache<K, V> {

    public record AdaptiveFailure(long eventSequence, RuntimeException cause) {
    }

    private final WorkloadAnalyzer<K> workloadAnalyzer;
    private final WorkloadClassifier workloadClassifier;
    private final PerformanceAnalyzer performanceAnalyzer;

    private final CacheEngine<K, V> cacheEngine;
    private final AdaptiveController<K, V> adaptiveController;
    private final boolean detailedTracingEnabled;
    private final List<WorkloadProfileHistoryRecord<K>> workloadProfileHistory;
    private final int evaluationInterval;

    private long lastEvaluationSequence;
    private long lastEvaluationHitCount;
    private long lastEvaluationMissCount;

    private long adaptiveFailureCount;
    private AdaptiveFailure lastAdaptiveFailure;

    public AdaptiveCache(
            int cacheCapacity,
            int windowCapacity,
            ReplacementPolicy<K, V> initialPolicy) {

        this(
                cacheCapacity,
                windowCapacity,
                initialPolicy,
                new AdaptiveControllerConfig());
    }

    public AdaptiveCache(
            int cacheCapacity,
            int windowCapacity,
            ReplacementPolicy<K, V> initialPolicy,
            AdaptiveControllerConfig controllerConfig) {

        this(
                cacheCapacity,
                windowCapacity,
                initialPolicy,
                controllerConfig,
                false);
    }

    public AdaptiveCache(
            int cacheCapacity,
            int windowCapacity,
            ReplacementPolicy<K, V> initialPolicy,
            AdaptiveControllerConfig controllerConfig,
            boolean detailedTracingEnabled) {

        this(
                cacheCapacity,
                windowCapacity,
                initialPolicy,
                controllerConfig,
                detailedTracingEnabled,
                null);
    }

    AdaptiveCache(
            int cacheCapacity,
            int windowCapacity,
            ReplacementPolicy<K, V> initialPolicy,
            AdaptiveControllerConfig controllerConfig,
            boolean detailedTracingEnabled,
            Function<ReplacementPolicyType, ReplacementPolicy<K, V>> policyFactory) {

        Objects.requireNonNull(
                initialPolicy,
                "Initial replacement policy cannot be null");

        Objects.requireNonNull(
                controllerConfig,
                "Controller configuration cannot be null");

        this.detailedTracingEnabled = detailedTracingEnabled;
        this.workloadProfileHistory = detailedTracingEnabled
                ? new ArrayList<>()
                : List.of();

        int configuredInterval = controllerConfig.getEvaluationInterval();
        this.evaluationInterval = configuredInterval > 0
                ? configuredInterval
                : windowCapacity;

        this.workloadAnalyzer = new WorkloadAnalyzer<>(windowCapacity);
        this.workloadClassifier = new WorkloadClassifier();
        this.performanceAnalyzer = new PerformanceAnalyzer();

        this.cacheEngine = new CacheEngine<>(
                cacheCapacity,
                initialPolicy,
                this::handleCacheEvent,
                performanceAnalyzer,
                detailedTracingEnabled);

        this.adaptiveController = policyFactory == null
                ? new AdaptiveController<>(
                        cacheEngine,
                        controllerConfig,
                        detailedTracingEnabled)
                : new AdaptiveController<>(
                        cacheEngine,
                        controllerConfig,
                        detailedTracingEnabled,
                        policyFactory);
    }

    public void put(K key, V value) {
        cacheEngine.put(key, value);
    }

    public Optional<V> get(K key) {
        return cacheEngine.get(key);
    }

    public int size() {
        return cacheEngine.size();
    }

    public int capacity() {
        return cacheEngine.capacity();
    }

    public ReplacementPolicyType getActivePolicyType() {
        return cacheEngine.getActivePolicyType();
    }

    public List<CacheEntrySnapshot<K, V>> getCacheSnapshot() {
        return cacheEngine.getCacheSnapshot();
    }

    public List<CacheEvictionRecord<K, V>> getEvictionHistory() {
        return cacheEngine.getEvictionHistory();
    }

    public List<WorkloadProfileHistoryRecord<K>> getWorkloadProfileHistory() {
        return List.copyOf(workloadProfileHistory);
    }

    public List<AdaptiveDecisionRecord> getAdaptiveDecisionHistory() {
        return adaptiveController.getDecisionHistory();
    }

    public WorkloadProfile<K> getCurrentWorkloadProfile() {
        return workloadAnalyzer.getCurrentProfile();
    }

    public PerformanceReport getPerformanceReport() {
        return performanceAnalyzer.getCurrentReport();
    }

    public long getAdaptiveFailureCount() {
        return adaptiveFailureCount;
    }

    public Optional<AdaptiveFailure> getLastAdaptiveFailure() {
        return Optional.ofNullable(lastAdaptiveFailure);
    }

    private void handleCacheEvent(CacheEvent<K> event) {

        try {
            evaluateAdaptiveState(event);
        } catch (RuntimeException failure) {
            adaptiveFailureCount++;
            lastAdaptiveFailure = new AdaptiveFailure(
                    event.sequence(),
                    failure);
        }
    }

    private void evaluateAdaptiveState(CacheEvent<K> event) {

        workloadAnalyzer.onEvent(event);

        if (!workloadAnalyzer.isWindowFull()
                || event.sequence() % evaluationInterval != 0) {
            return;
        }

        WorkloadProfile<K> profile =
                workloadAnalyzer.getCurrentProfile();

        performanceAnalyzer.recordWorkloadProfile(profile);

        WorkloadClassification classification =
                workloadClassifier.classify(profile);

        AdaptivePerformanceObservation observation =
                createPerformanceObservation(event.sequence());

        if (detailedTracingEnabled) {
            workloadProfileHistory.add(
                    new WorkloadProfileHistoryRecord<>(
                            event.sequence(),
                            profile,
                            classification));
        }

        adaptiveController.evaluate(
                classification,
                observation,
                event.sequence());
    }

    private AdaptivePerformanceObservation createPerformanceObservation(
            long eventSequence) {

        long hitCount = performanceAnalyzer.getHitCount();
        long missCount = performanceAnalyzer.getMissCount();
        long requestCount = performanceAnalyzer.getRequestCount();
        long totalProcessingNanos =
                performanceAnalyzer.getTotalRequestProcessingNanos();

        long intervalHitCount = hitCount - lastEvaluationHitCount;
        long intervalMissCount = missCount - lastEvaluationMissCount;
        long intervalRequestCount = eventSequence - lastEvaluationSequence;

        lastEvaluationSequence = eventSequence;
        lastEvaluationHitCount = hitCount;
        lastEvaluationMissCount = missCount;

        double averageRequestProcessingNanos = requestCount == 0
                ? 0.0
                : (double) totalProcessingNanos / requestCount;

        return new AdaptivePerformanceObservation(
                intervalRequestCount,
                intervalHitCount + intervalMissCount,
                intervalHitCount,
                totalProcessingNanos,
                averageRequestProcessingNanos);
    }
}
