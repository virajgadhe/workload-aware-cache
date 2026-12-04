package io.github.virajgadhe.cachemorph.adaptive;

import io.github.virajgadhe.cachemorph.cache.CacheEngine;
import io.github.virajgadhe.cachemorph.cache.FifoPolicy;
import io.github.virajgadhe.cachemorph.cache.LfuPolicy;
import io.github.virajgadhe.cachemorph.cache.LruPolicy;
import io.github.virajgadhe.cachemorph.cache.ReplacementPolicy;
import io.github.virajgadhe.cachemorph.cache.ReplacementPolicyType;
import io.github.virajgadhe.cachemorph.workload.WorkloadClassification;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;

public final class AdaptiveController<K, V> {

    private final CacheEngine<K, V> cacheEngine;
    private final AdaptiveControllerConfig config;
    private final boolean detailedTracingEnabled;
    private final List<AdaptiveDecisionRecord> decisionHistory;
    private final Function<ReplacementPolicyType, ReplacementPolicy<K, V>> policyFactory;

    private ReplacementPolicyType pendingPolicy;
    private int consecutiveRecommendations;
    private long implicitEvaluationSequence;
    private long lastObservedEvictionCount;
    private int cooldownRemaining;

    public AdaptiveController(
            CacheEngine<K, V> cacheEngine,
            AdaptiveControllerConfig config) {

        this(cacheEngine, config, false);
    }

    public AdaptiveController(
            CacheEngine<K, V> cacheEngine,
            AdaptiveControllerConfig config,
            boolean detailedTracingEnabled) {

        this(
                cacheEngine,
                config,
                detailedTracingEnabled,
                AdaptiveController::createPolicy);
    }

    AdaptiveController(
            CacheEngine<K, V> cacheEngine,
            AdaptiveControllerConfig config,
            boolean detailedTracingEnabled,
            Function<ReplacementPolicyType, ReplacementPolicy<K, V>> policyFactory) {

        this.cacheEngine = Objects.requireNonNull(
                cacheEngine, "Cache engine cannot be null");

        this.config = Objects.requireNonNull(
                config, "Controller configuration cannot be null");

        this.detailedTracingEnabled = detailedTracingEnabled;
        this.decisionHistory = detailedTracingEnabled
                ? new ArrayList<>()
                : List.of();

        this.policyFactory = Objects.requireNonNull(
                policyFactory, "Policy factory cannot be null");
    }

    public Optional<ReplacementPolicyType> evaluate(
            WorkloadClassification classification) {

        long sequence = detailedTracingEnabled
                ? ++implicitEvaluationSequence
                : 0;

        return evaluateInternal(classification, sequence);
    }

    public Optional<ReplacementPolicyType> evaluate(
            WorkloadClassification classification,
            long eventSequence) {

        if (eventSequence <= 0) {
            throw new IllegalArgumentException("Event sequence must be positive");
        }

        implicitEvaluationSequence = Math.max(
                implicitEvaluationSequence,
                eventSequence);

        return evaluateInternal(classification, eventSequence);
    }

    public List<AdaptiveDecisionRecord> getDecisionHistory() {
        return List.copyOf(decisionHistory);
    }

    private Optional<ReplacementPolicyType> evaluateInternal(
            WorkloadClassification classification,
            long eventSequence) {

        Objects.requireNonNull(
                classification,
                "Workload classification cannot be null");

        ReplacementPolicyType activeBefore =
                cacheEngine.getActivePolicyType();

        long evictionsSinceLastEvaluation = observeEvictions();

        boolean coolingDown = cooldownRemaining > 0;
        if (coolingDown) {
            cooldownRemaining--;
        }

        Optional<ReplacementPolicyType> candidate =
                selectCandidatePolicy(classification, activeBefore);

        if (candidate.isEmpty()) {
            resetPendingRecommendation();

            record(
                    eventSequence,
                    classification,
                    Optional.empty(),
                    0,
                    AdaptiveDecisionRecord.Action.NO_CANDIDATE,
                    activeBefore,
                    activeBefore,
                    0,
                    "Workload contains no operation data. No policy candidate was produced; pending recommendation was reset.",
                    null);

            return Optional.empty();
        }

        ReplacementPolicyType recommended = candidate.orElseThrow();
        String reason = detailedTracingEnabled
                ? recommendationReason(classification, recommended)
                : null;

        if (recommended == activeBefore) {
            resetPendingRecommendation();

            record(
                    eventSequence,
                    classification,
                    candidate,
                    0,
                    AdaptiveDecisionRecord.Action.RETAINED,
                    activeBefore,
                    activeBefore,
                    0,
                    detailedTracingEnabled
                            ? reason + " The recommended policy is already active; retaining it."
                            : null,
                    null);

            return Optional.empty();
        }

        if (coolingDown) {
            resetPendingRecommendation();

            record(
                    eventSequence,
                    classification,
                    candidate,
                    0,
                    AdaptiveDecisionRecord.Action.RETAINED,
                    activeBefore,
                    activeBefore,
                    0,
                    detailedTracingEnabled
                            ? reason + " A policy switch recently occurred; cooldown is still active."
                            : null,
                    null);

            return Optional.empty();
        }

        if (evictionsSinceLastEvaluation
                < config.getMinimumEvictionsPerEvaluation()) {
            int preservedConfirmations = pendingPolicy == recommended
                    ? consecutiveRecommendations
                    : 0;

            record(
                    eventSequence,
                    classification,
                    candidate,
                    preservedConfirmations,
                    AdaptiveDecisionRecord.Action.RETAINED,
                    activeBefore,
                    activeBefore,
                    0,
                    detailedTracingEnabled
                            ? reason + " Only " + evictionsSinceLastEvaluation
                                    + " eviction(s) occurred since the previous evaluation, below the required "
                                    + config.getMinimumEvictionsPerEvaluation()
                                    + "; no switch without cache pressure. Any pending confirmation is preserved."
                            : null,
                    null);

            return Optional.empty();
        }

        updatePendingRecommendation(recommended);
        int confirmationCount = consecutiveRecommendations;

        if (confirmationCount < config.getRequiredConsecutiveEvaluations()) {
            record(
                    eventSequence,
                    classification,
                    candidate,
                    confirmationCount,
                    AdaptiveDecisionRecord.Action.DEFERRED,
                    activeBefore,
                    activeBefore,
                    0,
                    detailedTracingEnabled
                            ? reason + " Confirmation " + confirmationCount + " of "
                                    + config.getRequiredConsecutiveEvaluations()
                                    + "; policy switch deferred."
                            : null,
                    null);

            return Optional.empty();
        }

        long startNanos = detailedTracingEnabled ? System.nanoTime() : 0;

        try {
            cacheEngine.switchPolicy(policyFactory.apply(recommended));

            long duration = detailedTracingEnabled
                    ? System.nanoTime() - startNanos
                    : 0;

            ReplacementPolicyType activeAfter =
                    cacheEngine.getActivePolicyType();

            resetPendingRecommendation();
            cooldownRemaining = config.getCooldownEvaluations();

            record(
                    eventSequence,
                    classification,
                    candidate,
                    confirmationCount,
                    AdaptiveDecisionRecord.Action.SWITCHED,
                    activeBefore,
                    activeAfter,
                    duration,
                    detailedTracingEnabled
                            ? reason + " Received " + confirmationCount
                                    + " consecutive recommendations; policy switch succeeded."
                            : null,
                    null);

            return Optional.of(recommended);

        } catch (RuntimeException exception) {

            long duration = detailedTracingEnabled
                    ? System.nanoTime() - startNanos
                    : 0;

            ReplacementPolicyType activeAfter =
                    cacheEngine.getActivePolicyType();

            resetPendingRecommendation();

            record(
                    eventSequence,
                    classification,
                    candidate,
                    confirmationCount,
                    AdaptiveDecisionRecord.Action.FAILED,
                    activeBefore,
                    activeAfter,
                    duration,
                    detailedTracingEnabled
                            ? reason + " Policy switch failed: "
                                    + exception.getClass().getSimpleName()
                                    + (exception.getMessage() == null
                                    ? "."
                                    : ": " + exception.getMessage())
                            : null,
                    exception);

            throw exception;
        }
    }

    private void record(
            long eventSequence,
            WorkloadClassification classification,
            Optional<ReplacementPolicyType> recommended,
            int confirmationCount,
            AdaptiveDecisionRecord.Action action,
            ReplacementPolicyType activeBefore,
            ReplacementPolicyType activeAfter,
            long duration,
            String explanation,
            RuntimeException failure) {

        if (!detailedTracingEnabled || eventSequence <= 0) {
            return;
        }

        decisionHistory.add(new AdaptiveDecisionRecord(
                eventSequence,
                classification,
                recommended,
                confirmationCount,
                action,
                activeBefore,
                activeAfter,
                duration,
                explanation,
                Optional.ofNullable(failure)
                        .map(exception -> exception.getClass().getName()),
                Optional.ofNullable(failure)
                        .map(RuntimeException::getMessage)));
    }

    private String recommendationReason(
            WorkloadClassification classification,
            ReplacementPolicyType recommended) {

        double concentration = classification.getFrequencyConcentration();
        double reuseRate = classification.getReuseRate();

        if (recommended == ReplacementPolicyType.LFU) {
            return String.format(
                    Locale.ROOT,
                    "Frequency concentration %.3f meets LFU threshold %.3f or remains within hysteresis margin %.3f.",
                    concentration,
                    config.getLfuConcentrationThreshold(),
                    config.getHysteresisMargin());
        }

        if (recommended == ReplacementPolicyType.LRU) {
            return String.format(
                    Locale.ROOT,
                    "Concentration %.3f is below LFU threshold %.3f, while reuse rate %.3f meets LRU threshold %.3f or remains within hysteresis margin %.3f.",
                    concentration,
                    config.getLfuConcentrationThreshold(),
                    reuseRate,
                    config.getLruReuseRateThreshold(),
                    config.getHysteresisMargin());
        }

        return String.format(
                Locale.ROOT,
                "Concentration %.3f is below LFU threshold %.3f and reuse rate %.3f is below LRU threshold %.3f.",
                concentration,
                config.getLfuConcentrationThreshold(),
                reuseRate,
                config.getLruReuseRateThreshold());
    }

    private long observeEvictions() {

        long evictionCount = cacheEngine.getEvictionCount();
        long evictionsSinceLastEvaluation =
                evictionCount - lastObservedEvictionCount;

        lastObservedEvictionCount = evictionCount;

        return evictionsSinceLastEvaluation;
    }

    private Optional<ReplacementPolicyType> selectCandidatePolicy(
            WorkloadClassification classification,
            ReplacementPolicyType activePolicy) {

        if (classification.getOperationMix()
                == WorkloadClassification.OperationMix.NO_DATA) {
            return Optional.empty();
        }

        if (isPolicySuitable(activePolicy, classification)) {
            return Optional.of(activePolicy);
        }

        if (classification.getFrequencyConcentration()
                >= config.getLfuConcentrationThreshold()) {
            return Optional.of(ReplacementPolicyType.LFU);
        }

        if (classification.getReuseRate()
                >= config.getLruReuseRateThreshold()) {
            return Optional.of(ReplacementPolicyType.LRU);
        }

        return Optional.of(ReplacementPolicyType.FIFO);
    }

    private boolean isPolicySuitable(
            ReplacementPolicyType policy,
            WorkloadClassification classification) {

        double concentration = classification.getFrequencyConcentration();
        double reuseRate = classification.getReuseRate();
        double margin = config.getHysteresisMargin();

        return switch (policy) {
            case LFU -> concentration
                    >= config.getLfuConcentrationThreshold() - margin;
            case LRU -> concentration
                    < config.getLfuConcentrationThreshold()
                    && reuseRate
                    >= config.getLruReuseRateThreshold() - margin;
            case FIFO -> concentration
                    < config.getLfuConcentrationThreshold()
                    && reuseRate
                    < config.getLruReuseRateThreshold();
        };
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

    private static <K, V> ReplacementPolicy<K, V> createPolicy(
            ReplacementPolicyType policyType) {

        return switch (policyType) {
            case FIFO -> new FifoPolicy<>();
            case LRU -> new LruPolicy<>();
            case LFU -> new LfuPolicy<>();
        };
    }
}
