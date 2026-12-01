package io.github.virajgadhe.cachemorph.adaptive;

public final class AdaptiveControllerConfig {

    private static final double DEFAULT_LFU_THRESHOLD = 0.50;
    private static final double DEFAULT_LRU_THRESHOLD = 0.50;
    private static final int DEFAULT_REQUIRED_OBSERVATIONS = 2;
    private static final double DEFAULT_MINIMUM_IMPROVEMENT_MARGIN = 0.02;
    private static final int DEFAULT_MINIMUM_EVIDENCE_OBSERVATIONS = 2;
    private static final int DEFAULT_COOLDOWN_EVALUATIONS = 2;
    private static final int DEFAULT_EVALUATION_INTERVAL = 0;
    private static final double DEFAULT_MAX_SWITCH_OVERHEAD_FRACTION = 0.05;

    private final double lfuConcentrationThreshold;
    private final double lruReuseRateThreshold;
    private final int requiredObservationCycles;
    private final double minimumImprovementMargin;
    private final int minimumEvidenceObservations;
    private final int cooldownEvaluations;
    private final int evaluationInterval;
    private final double maxSwitchOverheadFraction;

    public AdaptiveControllerConfig() {
        this(
                DEFAULT_LFU_THRESHOLD,
                DEFAULT_LRU_THRESHOLD,
                DEFAULT_REQUIRED_OBSERVATIONS);
    }

    public AdaptiveControllerConfig(
            double lfuConcentrationThreshold,
            double lruReuseRateThreshold,
            int requiredObservationCycles) {

        this(
                lfuConcentrationThreshold,
                lruReuseRateThreshold,
                requiredObservationCycles,
                DEFAULT_MINIMUM_IMPROVEMENT_MARGIN,
                DEFAULT_MINIMUM_EVIDENCE_OBSERVATIONS,
                DEFAULT_COOLDOWN_EVALUATIONS,
                DEFAULT_EVALUATION_INTERVAL,
                DEFAULT_MAX_SWITCH_OVERHEAD_FRACTION);
    }

    public AdaptiveControllerConfig(
            double lfuConcentrationThreshold,
            double lruReuseRateThreshold,
            int requiredObservationCycles,
            double minimumImprovementMargin,
            int minimumEvidenceObservations,
            int cooldownEvaluations,
            int evaluationInterval,
            double maxSwitchOverheadFraction) {

        validateThreshold(lfuConcentrationThreshold, "LFU concentration threshold");
        validateThreshold(lruReuseRateThreshold, "LRU reuse rate threshold");
        validateThreshold(minimumImprovementMargin, "Minimum improvement margin");
        validateThreshold(
                maxSwitchOverheadFraction,
                "Maximum switch overhead fraction");

        if (requiredObservationCycles <= 0) {
            throw new IllegalArgumentException(
                    "Required observation cycles must be positive");
        }

        if (minimumEvidenceObservations <= 0) {
            throw new IllegalArgumentException(
                    "Minimum evidence observations must be positive");
        }

        if (cooldownEvaluations < 0) {
            throw new IllegalArgumentException(
                    "Cooldown evaluations cannot be negative");
        }

        if (evaluationInterval < 0) {
            throw new IllegalArgumentException(
                    "Evaluation interval cannot be negative");
        }

        this.lfuConcentrationThreshold = lfuConcentrationThreshold;
        this.lruReuseRateThreshold = lruReuseRateThreshold;
        this.requiredObservationCycles = requiredObservationCycles;
        this.minimumImprovementMargin = minimumImprovementMargin;
        this.minimumEvidenceObservations = minimumEvidenceObservations;
        this.cooldownEvaluations = cooldownEvaluations;
        this.evaluationInterval = evaluationInterval;
        this.maxSwitchOverheadFraction = maxSwitchOverheadFraction;
    }

    public double getLfuConcentrationThreshold() {
        return lfuConcentrationThreshold;
    }

    public double getLruReuseRateThreshold() {
        return lruReuseRateThreshold;
    }

    /**
     * Number of independent (non-overlapping) observations that must agree
     * before a policy switch is considered.
     */
    public int getRequiredObservationCycles() {
        return requiredObservationCycles;
    }

    /**
     * Retained for source compatibility with the original controller API.
     */
    public int getRequiredConsecutiveEvaluations() {
        return requiredObservationCycles;
    }

    public double getMinimumImprovementMargin() {
        return minimumImprovementMargin;
    }

    public int getMinimumEvidenceObservations() {
        return minimumEvidenceObservations;
    }

    public int getCooldownEvaluations() {
        return cooldownEvaluations;
    }

    /**
     * Requests between controller evaluations. Zero means one workload window.
     */
    public int getEvaluationInterval() {
        return evaluationInterval;
    }

    public double getMaxSwitchOverheadFraction() {
        return maxSwitchOverheadFraction;
    }

    private static void validateThreshold(double threshold, String name) {

        if (!Double.isFinite(threshold) || threshold < 0.0 || threshold > 1.0) {
            throw new IllegalArgumentException(
                    name + " must be finite and between 0.0 and 1.0");
        }
    }
}
