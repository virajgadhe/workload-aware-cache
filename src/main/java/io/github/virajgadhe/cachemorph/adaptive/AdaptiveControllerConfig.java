package io.github.virajgadhe.cachemorph.adaptive;

public final class AdaptiveControllerConfig {

    private static final double DEFAULT_LFU_THRESHOLD = 0.08;
    private static final double DEFAULT_LRU_THRESHOLD = 0.75;
    private static final int DEFAULT_REQUIRED_EVALUATIONS = 3;
    private static final double DEFAULT_HYSTERESIS_MARGIN = 0.02;
    private static final int DEFAULT_COOLDOWN_EVALUATIONS = 4;
    private static final int DEFAULT_MINIMUM_EVICTIONS = 1;

    private final double lfuConcentrationThreshold;
    private final double lruReuseRateThreshold;
    private final int requiredConsecutiveEvaluations;
    private final double hysteresisMargin;
    private final int cooldownEvaluations;
    private final int minimumEvictionsPerEvaluation;

    public AdaptiveControllerConfig() {
        this(
                DEFAULT_LFU_THRESHOLD,
                DEFAULT_LRU_THRESHOLD,
                DEFAULT_REQUIRED_EVALUATIONS,
                DEFAULT_HYSTERESIS_MARGIN,
                DEFAULT_COOLDOWN_EVALUATIONS,
                DEFAULT_MINIMUM_EVICTIONS);
    }

    public AdaptiveControllerConfig(
            double lfuConcentrationThreshold,
            double lruReuseRateThreshold,
            int requiredConsecutiveEvaluations) {

        this(
                lfuConcentrationThreshold,
                lruReuseRateThreshold,
                requiredConsecutiveEvaluations,
                DEFAULT_HYSTERESIS_MARGIN,
                DEFAULT_COOLDOWN_EVALUATIONS,
                DEFAULT_MINIMUM_EVICTIONS);
    }

    public AdaptiveControllerConfig(
            double lfuConcentrationThreshold,
            double lruReuseRateThreshold,
            int requiredConsecutiveEvaluations,
            double hysteresisMargin,
            int cooldownEvaluations,
            int minimumEvictionsPerEvaluation) {

        validateThreshold(lfuConcentrationThreshold, "LFU concentration threshold");
        validateThreshold(lruReuseRateThreshold, "LRU reuse rate threshold");
        validateThreshold(hysteresisMargin, "Hysteresis margin");

        if (requiredConsecutiveEvaluations <= 0) {
            throw new IllegalArgumentException(
                    "Required consecutive evaluations must be positive");
        }

        if (cooldownEvaluations < 0) {
            throw new IllegalArgumentException(
                    "Cooldown evaluations cannot be negative");
        }

        if (minimumEvictionsPerEvaluation < 0) {
            throw new IllegalArgumentException(
                    "Minimum evictions per evaluation cannot be negative");
        }

        this.lfuConcentrationThreshold = lfuConcentrationThreshold;
        this.lruReuseRateThreshold = lruReuseRateThreshold;
        this.requiredConsecutiveEvaluations = requiredConsecutiveEvaluations;
        this.hysteresisMargin = hysteresisMargin;
        this.cooldownEvaluations = cooldownEvaluations;
        this.minimumEvictionsPerEvaluation = minimumEvictionsPerEvaluation;
    }

    public double getLfuConcentrationThreshold() {
        return lfuConcentrationThreshold;
    }

    public double getLruReuseRateThreshold() {
        return lruReuseRateThreshold;
    }

    public int getRequiredConsecutiveEvaluations() {
        return requiredConsecutiveEvaluations;
    }

    public double getHysteresisMargin() {
        return hysteresisMargin;
    }

    public int getCooldownEvaluations() {
        return cooldownEvaluations;
    }

    public int getMinimumEvictionsPerEvaluation() {
        return minimumEvictionsPerEvaluation;
    }

    private static void validateThreshold(double threshold, String name) {

        if (!Double.isFinite(threshold) || threshold < 0.0 || threshold > 1.0) {
            throw new IllegalArgumentException(
                    name + " must be finite and between 0.0 and 1.0");
        }
    }
}
