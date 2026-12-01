package io.github.virajgadhe.cachemorph.adaptive;

import io.github.virajgadhe.cachemorph.cache.CacheEngine;
import io.github.virajgadhe.cachemorph.cache.FifoPolicy;
import io.github.virajgadhe.cachemorph.cache.LfuPolicy;
import io.github.virajgadhe.cachemorph.cache.LruPolicy;
import io.github.virajgadhe.cachemorph.cache.ReplacementPolicy;
import io.github.virajgadhe.cachemorph.cache.ReplacementPolicyType;
import io.github.virajgadhe.cachemorph.workload.WorkloadClassification;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;

public final class AdaptiveController<K, V> {

    private static final double EVIDENCE_SMOOTHING = 0.5;

    private final CacheEngine<K, V> cacheEngine;
    private final AdaptiveControllerConfig config;
    private final boolean detailedTracingEnabled;
    private final List<AdaptiveDecisionRecord> decisionHistory;
    private final Function<ReplacementPolicyType, ReplacementPolicy<K, V>> policyFactory;
    private final Map<WorkloadSignature, EnumMap<ReplacementPolicyType, PolicyEvidence>>
            performanceEvidence;

    private ReplacementPolicyType pendingPolicy;
    private int consecutiveRecommendations;
    private long implicitEvaluationSequence;

    private long evaluationsSinceLastSwitch;
    private long lastSwitchDurationNanos;
    private long cumulativeSwitchOverheadNanos;
    private boolean performanceDegraded;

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

        this.performanceEvidence = new HashMap<>();
    }

    public Optional<ReplacementPolicyType> evaluate(
            WorkloadClassification classification) {

        long sequence = detailedTracingEnabled
                ? ++implicitEvaluationSequence
                : 0;

        return evaluateInternal(
                classification,
                AdaptivePerformanceObservation.none(),
                sequence);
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

        return evaluateInternal(
                classification,
                AdaptivePerformanceObservation.none(),
                eventSequence);
    }

    public Optional<ReplacementPolicyType> evaluate(
            WorkloadClassification classification,
            AdaptivePerformanceObservation observation,
            long eventSequence) {

        if (eventSequence <= 0) {
            throw new IllegalArgumentException("Event sequence must be positive");
        }

        implicitEvaluationSequence = Math.max(
                implicitEvaluationSequence,
                eventSequence);

        return evaluateInternal(
                classification,
                Objects.requireNonNull(
                        observation,
                        "Performance observation cannot be null"),
                eventSequence);
    }

    public List<AdaptiveDecisionRecord> getDecisionHistory() {
        return List.copyOf(decisionHistory);
    }

    private Optional<ReplacementPolicyType> evaluateInternal(
            WorkloadClassification classification,
            AdaptivePerformanceObservation observation,
            long eventSequence) {

        Objects.requireNonNull(
                classification,
                "Workload classification cannot be null");

        evaluationsSinceLastSwitch++;

        ReplacementPolicyType activeBefore =
                cacheEngine.getActivePolicyType();

        WorkloadSignature signature = WorkloadSignature.from(classification);

        observePerformance(signature, activeBefore, observation);

        Optional<Candidate> candidate =
                selectCandidatePolicy(classification, signature, activeBefore);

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
                    explain("Workload contains no operation data. "
                            + "No policy candidate was produced; "
                            + "pending recommendation was reset."),
                    null);

            return Optional.empty();
        }

        ReplacementPolicyType recommended = candidate.get().policy();
        String reason = candidate.get().performanceDriven()
                ? performanceReason(signature, activeBefore, recommended)
                : recommendationReason(classification, recommended);

        if (recommended == activeBefore) {
            resetPendingRecommendation();

            record(
                    eventSequence,
                    classification,
                    Optional.of(recommended),
                    0,
                    AdaptiveDecisionRecord.Action.RETAINED,
                    activeBefore,
                    activeBefore,
                    0,
                    explain(reason
                            + " The recommended policy is already active; "
                            + "retaining it."),
                    null);

            return Optional.empty();
        }

        updatePendingRecommendation(recommended);
        int confirmationCount = consecutiveRecommendations;

        if (confirmationCount < config.getRequiredObservationCycles()) {
            record(
                    eventSequence,
                    classification,
                    Optional.of(recommended),
                    confirmationCount,
                    AdaptiveDecisionRecord.Action.DEFERRED,
                    activeBefore,
                    activeBefore,
                    0,
                    explain(reason + " Confirmation " + confirmationCount
                            + " of " + config.getRequiredObservationCycles()
                            + "; policy switch deferred."),
                    null);

            return Optional.empty();
        }

        if (!performanceSupportsSwitch(
                classification,
                signature,
                activeBefore,
                recommended)) {
            record(
                    eventSequence,
                    classification,
                    Optional.of(recommended),
                    confirmationCount,
                    AdaptiveDecisionRecord.Action.DEFERRED,
                    activeBefore,
                    activeBefore,
                    0,
                    explain(reason
                            + " Observed hit-ratio evidence does not yet show "
                            + "that the candidate policy is better; switch deferred."),
                    null);

            return Optional.empty();
        }

        long effectiveCooldown = effectiveCooldown(observation);

        if (evaluationsSinceLastSwitch < effectiveCooldown) {
            record(
                    eventSequence,
                    classification,
                    Optional.of(recommended),
                    confirmationCount,
                    AdaptiveDecisionRecord.Action.DEFERRED,
                    activeBefore,
                    activeBefore,
                    0,
                    explain(reason + " Cooldown is "
                            + evaluationsSinceLastSwitch + " of "
                            + effectiveCooldown + " evaluations; switch deferred."),
                    null);

            return Optional.empty();
        }

        if (!switchCostWithinBudget(observation)) {
            record(
                    eventSequence,
                    classification,
                    Optional.of(recommended),
                    confirmationCount,
                    AdaptiveDecisionRecord.Action.DEFERRED,
                    activeBefore,
                    activeBefore,
                    0,
                    explain(reason + " Switching overhead budget of "
                            + Math.round(config.getMaxSwitchOverheadFraction() * 100)
                            + "% of processing time would be exceeded; "
                            + "switch deferred."),
                    null);

            return Optional.empty();
        }

        long startNanos = System.nanoTime();

        try {
            cacheEngine.switchPolicy(policyFactory.apply(recommended));

            long duration = System.nanoTime() - startNanos;

            ReplacementPolicyType activeAfter =
                    cacheEngine.getActivePolicyType();

            recordSwitchCost(duration);
            resetPendingRecommendation();

            record(
                    eventSequence,
                    classification,
                    Optional.of(recommended),
                    confirmationCount,
                    AdaptiveDecisionRecord.Action.SWITCHED,
                    activeBefore,
                    activeAfter,
                    duration,
                    explain(reason + " Received " + confirmationCount
                            + " independent recommendations; "
                            + "policy switch succeeded."),
                    null);

            return Optional.of(recommended);

        } catch (RuntimeException exception) {

            long duration = System.nanoTime() - startNanos;

            ReplacementPolicyType activeAfter =
                    cacheEngine.getActivePolicyType();

            recordSwitchCost(duration);
            resetPendingRecommendation();

            record(
                    eventSequence,
                    classification,
                    Optional.of(recommended),
                    confirmationCount,
                    AdaptiveDecisionRecord.Action.FAILED,
                    activeBefore,
                    activeAfter,
                    duration,
                    explain(reason + " Policy switch failed: "
                            + exception.getClass().getSimpleName()
                            + (exception.getMessage() == null
                            ? "."
                            : ": " + exception.getMessage())),
                    exception);

            throw exception;
        }
    }

    private void observePerformance(
            WorkloadSignature signature,
            ReplacementPolicyType activePolicy,
            AdaptivePerformanceObservation observation) {

        if (!observation.hasReadData()) {
            performanceDegraded = false;
            return;
        }

        PolicyEvidence evidence = evidenceFor(signature, activePolicy);
        double previousEwma = evidence.observationCount == 0
                ? Double.NaN
                : evidence.hitRatioEwma;

        double intervalHitRatio = observation.getIntervalHitRatio();
        evidence.observe(intervalHitRatio);

        performanceDegraded = !Double.isNaN(previousEwma)
                && intervalHitRatio + config.getMinimumImprovementMargin()
                < previousEwma;
    }

    private Optional<Candidate> selectCandidatePolicy(
            WorkloadClassification classification,
            WorkloadSignature signature,
            ReplacementPolicyType activePolicy) {

        if (classification.getOperationMix()
                == WorkloadClassification.OperationMix.NO_DATA) {
            return Optional.empty();
        }

        ReplacementPolicyType featureCandidate =
                featureCandidate(classification);

        ReplacementPolicyType evidencedAlternative =
                bestEvidencedAlternative(signature, activePolicy);

        if (evidencedAlternative != null) {

            if (featureCandidate == activePolicy) {
                return Optional.of(new Candidate(evidencedAlternative, true));
            }

            PolicyEvidence featureEvidence =
                    evidenceOrNull(signature, featureCandidate);

            PolicyEvidence activeEvidence =
                    evidenceOrNull(signature, activePolicy);

            if (hasSufficientEvidence(featureEvidence)
                    && activeEvidence != null
                    && featureEvidence.hitRatioEwma
                    < activeEvidence.hitRatioEwma
                    + config.getMinimumImprovementMargin()) {

                // The feature-based candidate has already been measured in
                // this regime and was not better than the active policy.
                return Optional.of(new Candidate(evidencedAlternative, true));
            }
        }

        return Optional.of(new Candidate(featureCandidate, false));
    }

    private ReplacementPolicyType featureCandidate(
            WorkloadClassification classification) {

        if (classification.getFrequencyConcentration()
                >= config.getLfuConcentrationThreshold()) {
            return ReplacementPolicyType.LFU;
        }

        if (classification.getReuseRate()
                >= config.getLruReuseRateThreshold()) {
            return ReplacementPolicyType.LRU;
        }

        return ReplacementPolicyType.FIFO;
    }

    private ReplacementPolicyType bestEvidencedAlternative(
            WorkloadSignature signature,
            ReplacementPolicyType activePolicy) {

        EnumMap<ReplacementPolicyType, PolicyEvidence> evidence =
                performanceEvidence.get(signature);

        if (evidence == null) {
            return null;
        }

        PolicyEvidence activeEvidence = evidence.get(activePolicy);

        if (!hasSufficientEvidence(activeEvidence)) {
            return null;
        }

        double requiredHitRatio = activeEvidence.hitRatioEwma
                + config.getMinimumImprovementMargin();

        ReplacementPolicyType bestAlternative = null;
        double bestHitRatio = requiredHitRatio;

        for (ReplacementPolicyType policy : ReplacementPolicyType.values()) {

            if (policy == activePolicy) {
                continue;
            }

            PolicyEvidence candidateEvidence = evidence.get(policy);

            if (hasSufficientEvidence(candidateEvidence)
                    && candidateEvidence.hitRatioEwma >= bestHitRatio) {

                bestAlternative = policy;
                bestHitRatio = candidateEvidence.hitRatioEwma;
            }
        }

        return bestAlternative;
    }

    private boolean performanceSupportsSwitch(
            WorkloadClassification classification,
            WorkloadSignature signature,
            ReplacementPolicyType activePolicy,
            ReplacementPolicyType candidatePolicy) {

        EnumMap<ReplacementPolicyType, PolicyEvidence> evidence =
                performanceEvidence.get(signature);

        if (evidence == null) {
            return true;
        }

        PolicyEvidence activeEvidence = evidence.get(activePolicy);
        PolicyEvidence candidateEvidence = evidence.get(candidatePolicy);

        boolean activeReliable = hasSufficientEvidence(activeEvidence);
        boolean candidateReliable = hasSufficientEvidence(candidateEvidence);

        if (candidateReliable && activeReliable) {
            return candidateEvidence.hitRatioEwma
                    >= activeEvidence.hitRatioEwma
                    + config.getMinimumImprovementMargin();
        }

        if (activeReliable) {
            // The candidate has never run in this workload regime. Replacing
            // a reliable policy is justified by actual degradation or by a
            // feature signal that clears its threshold by the same margin.
            return performanceDegraded
                    || featureClearlyPrefers(classification, candidatePolicy);
        }

        return true;
    }

    private boolean featureClearlyPrefers(
            WorkloadClassification classification,
            ReplacementPolicyType candidatePolicy) {

        double margin = config.getMinimumImprovementMargin();

        return switch (candidatePolicy) {
            case LFU -> classification.getFrequencyConcentration()
                    >= config.getLfuConcentrationThreshold() + margin;
            case LRU -> classification.getFrequencyConcentration()
                    < config.getLfuConcentrationThreshold()
                    && classification.getReuseRate()
                    >= config.getLruReuseRateThreshold() + margin;
            case FIFO -> classification.getFrequencyConcentration()
                    < config.getLfuConcentrationThreshold() - margin
                    && classification.getReuseRate()
                    < config.getLruReuseRateThreshold() - margin;
        };
    }

    private PolicyEvidence evidenceOrNull(
            WorkloadSignature signature,
            ReplacementPolicyType policy) {

        EnumMap<ReplacementPolicyType, PolicyEvidence> evidence =
                performanceEvidence.get(signature);

        return evidence == null ? null : evidence.get(policy);
    }

    private boolean hasSufficientEvidence(PolicyEvidence evidence) {
        return evidence != null
                && evidence.observationCount
                >= config.getMinimumEvidenceObservations();
    }

    private long effectiveCooldown(
            AdaptivePerformanceObservation observation) {

        long cooldown = config.getCooldownEvaluations();

        if (lastSwitchDurationNanos <= 0
                || observation.averageRequestProcessingNanos() <= 0.0
                || observation.intervalRequestCount() <= 0) {
            return cooldown;
        }

        double intervalProcessingNanos =
                observation.averageRequestProcessingNanos()
                        * observation.intervalRequestCount();

        long amortizationEvaluations = (long) Math.ceil(
                lastSwitchDurationNanos / intervalProcessingNanos);

        return Math.max(cooldown, amortizationEvaluations);
    }

    private boolean switchCostWithinBudget(
            AdaptivePerformanceObservation observation) {

        if (observation.totalProcessingNanos() <= 0
                || lastSwitchDurationNanos <= 0) {
            return true;
        }

        double projectedOverhead = cumulativeSwitchOverheadNanos
                + (double) lastSwitchDurationNanos;

        return projectedOverhead
                <= config.getMaxSwitchOverheadFraction()
                * observation.totalProcessingNanos();
    }

    private void recordSwitchCost(long durationNanos) {

        lastSwitchDurationNanos = durationNanos;
        cumulativeSwitchOverheadNanos += durationNanos;
        evaluationsSinceLastSwitch = 0;
    }

    private PolicyEvidence evidenceFor(
            WorkloadSignature signature,
            ReplacementPolicyType policy) {

        return performanceEvidence
                .computeIfAbsent(
                        signature,
                        ignored -> new EnumMap<>(ReplacementPolicyType.class))
                .computeIfAbsent(policy, ignored -> new PolicyEvidence());
    }

    private String explain(String explanation) {
        return detailedTracingEnabled ? explanation : "";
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

    private String performanceReason(
            WorkloadSignature signature,
            ReplacementPolicyType activePolicy,
            ReplacementPolicyType recommended) {

        if (!detailedTracingEnabled) {
            return "";
        }

        EnumMap<ReplacementPolicyType, PolicyEvidence> evidence =
                performanceEvidence.get(signature);

        double activeHitRatio = evidence == null
                ? 0.0
                : evidence.getOrDefault(
                        activePolicy,
                        new PolicyEvidence()).hitRatioEwma;

        double recommendedHitRatio = evidence == null
                ? 0.0
                : evidence.getOrDefault(
                        recommended,
                        new PolicyEvidence()).hitRatioEwma;

        return String.format(
                Locale.ROOT,
                "Observed hit ratio for %s (%.3f) exceeds %s (%.3f) "
                        + "by the required margin; performance evidence "
                        + "has priority.",
                recommended,
                recommendedHitRatio,
                activePolicy,
                activeHitRatio);
    }

    private String recommendationReason(
            WorkloadClassification classification,
            ReplacementPolicyType recommended) {

        if (!detailedTracingEnabled) {
            return "";
        }

        double concentration = classification.getFrequencyConcentration();
        double reuseRate = classification.getReuseRate();

        if (recommended == ReplacementPolicyType.LFU) {
            return String.format(
                    Locale.ROOT,
                    "Frequency concentration %.3f reached LFU threshold %.3f; LFU has priority.",
                    concentration,
                    config.getLfuConcentrationThreshold());
        }

        if (recommended == ReplacementPolicyType.LRU) {
            return String.format(
                    Locale.ROOT,
                    "Concentration %.3f is below LFU threshold %.3f, while reuse rate %.3f reached LRU threshold %.3f.",
                    concentration,
                    config.getLfuConcentrationThreshold(),
                    reuseRate,
                    config.getLruReuseRateThreshold());
        }

        return String.format(
                Locale.ROOT,
                "Concentration %.3f is below LFU threshold %.3f and reuse rate %.3f is below LRU threshold %.3f.",
                concentration,
                config.getLfuConcentrationThreshold(),
                reuseRate,
                config.getLruReuseRateThreshold());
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

    private record Candidate(
            ReplacementPolicyType policy,
            boolean performanceDriven) {
    }

    private record WorkloadSignature(
            int concentrationBucket,
            int reuseBucket) {

        private static WorkloadSignature from(
                WorkloadClassification classification) {

            return new WorkloadSignature(
                    bucket(classification.getFrequencyConcentration()),
                    bucket(classification.getReuseRate()));
        }

        private static int bucket(double value) {
            return (int) Math.min(4, Math.max(0, Math.round(value * 4.0)));
        }
    }

    private static final class PolicyEvidence {

        private double hitRatioEwma;
        private int observationCount;

        private void observe(double hitRatio) {

            if (observationCount == 0) {
                hitRatioEwma = hitRatio;
            } else {
                hitRatioEwma = EVIDENCE_SMOOTHING * hitRatio
                        + (1.0 - EVIDENCE_SMOOTHING) * hitRatioEwma;
            }

            observationCount++;
        }
    }
}
