package io.github.virajgadhe.cachemorph.adaptive;

import io.github.virajgadhe.cachemorph.cache.CacheEngine;
import io.github.virajgadhe.cachemorph.cache.FifoPolicy;
import io.github.virajgadhe.cachemorph.cache.LfuPolicy;
import io.github.virajgadhe.cachemorph.cache.LruPolicy;
import io.github.virajgadhe.cachemorph.cache.ReplacementPolicy;
import io.github.virajgadhe.cachemorph.cache.ReplacementPolicyType;
import io.github.virajgadhe.cachemorph.workload.WorkloadClassification;

import java.util.Objects;
import java.util.Optional;

public final class AdaptiveController<K, V> {

    private final CacheEngine<K, V> cacheEngine;
    private final AdaptiveControllerConfig config;

    private ReplacementPolicyType pendingPolicy;
    private int consecutiveRecommendations;

    public AdaptiveController(
            CacheEngine<K, V> cacheEngine,
            AdaptiveControllerConfig config) {

        this.cacheEngine = Objects.requireNonNull(
                cacheEngine,
                "Cache engine cannot be null");

        this.config = Objects.requireNonNull(
                config,
                "Controller configuration cannot be null");
    }

    /**
     * Evaluates the workload and switches policy when the same
     * alternative policy has been recommended consistently.
     *
     * @return the activated policy type when a switch succeeds,
     *         otherwise an empty Optional
     */
    public Optional<ReplacementPolicyType> evaluate(
            WorkloadClassification classification) {

        Objects.requireNonNull(
                classification,
                "Workload classification cannot be null");

        Optional<ReplacementPolicyType> candidate = selectCandidatePolicy(classification);

        if (candidate.isEmpty()) {
            resetPendingRecommendation();
            return Optional.empty();
        }

        ReplacementPolicyType recommendedPolicy = candidate.get();

        ReplacementPolicyType activePolicy = cacheEngine.getActivePolicyType();

        if (recommendedPolicy == activePolicy) {
            resetPendingRecommendation();
            return Optional.empty();
        }

        updatePendingRecommendation(recommendedPolicy);

        if (consecutiveRecommendations < config.getRequiredConsecutiveEvaluations()) {
            return Optional.empty();
        }

        try {
            cacheEngine.switchPolicy(createPolicy(recommendedPolicy));
        } catch (RuntimeException exception) {

            // Require fresh confirmation after a failed transition.
            resetPendingRecommendation();

            throw exception;
        }

        resetPendingRecommendation();

        return Optional.of(recommendedPolicy);
    }

    private Optional<ReplacementPolicyType> selectCandidatePolicy(
            WorkloadClassification classification) {

        if (classification.getOperationMix() == WorkloadClassification.OperationMix.NO_DATA) {
            return Optional.empty();
        }

        if (classification.getFrequencyConcentration() >= config.getLfuConcentrationThreshold()) {
            return Optional.of(ReplacementPolicyType.LFU);
        }

        if (classification.getReuseRate() >= config.getLruReuseRateThreshold()) {
            return Optional.of(ReplacementPolicyType.LRU);
        }

        return Optional.of(ReplacementPolicyType.FIFO);
    }

    private void updatePendingRecommendation(
            ReplacementPolicyType recommendedPolicy) {

        if (recommendedPolicy == pendingPolicy) {
            consecutiveRecommendations++;
        } else {
            pendingPolicy = recommendedPolicy;
            consecutiveRecommendations = 1;
        }
    }

    private void resetPendingRecommendation() {
        pendingPolicy = null;
        consecutiveRecommendations = 0;
    }

    private ReplacementPolicy<K, V> createPolicy(
            ReplacementPolicyType policyType) {

        return switch (policyType) {
            case FIFO -> new FifoPolicy<>();
            case LRU -> new LruPolicy<>();
            case LFU -> new LfuPolicy<>();
        };
    }
}
