package io.github.virajgadhe.cachemorph.adaptive;

public final class AdaptiveControllerConfig {

    private static final double DEFAULT_LFU_THRESHOLD = 0.50;
    private static final double DEFAULT_LRU_THRESHOLD = 0.50;
    private static final int DEFAULT_REQUIRED_EVALUATIONS = 3;

    private final double lfuConcentrationThreshold;
    private final double lruReuseRateThreshold;
    private final int requiredConsecutiveEvaluations;

    public AdaptiveControllerConfig() {
        this(
                DEFAULT_LFU_THRESHOLD,
                DEFAULT_LRU_THRESHOLD,
                DEFAULT_REQUIRED_EVALUATIONS);
    }

    public AdaptiveControllerConfig(
            double lfuConcentrationThreshold,
            double lruReuseRateThreshold,
            int requiredConsecutiveEvaluations) {

        validateThreshold(lfuConcentrationThreshold, "LFU concentration threshold");
        validateThreshold(lruReuseRateThreshold, "LRU reuse rate threshold");

        if (requiredConsecutiveEvaluations <= 0) {
            throw new IllegalArgumentException(
                    "Required consecutive evaluations must be positive");
        }

        this.lfuConcentrationThreshold = lfuConcentrationThreshold;
        this.lruReuseRateThreshold = lruReuseRateThreshold;
        this.requiredConsecutiveEvaluations = requiredConsecutiveEvaluations;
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

    private static void validateThreshold(double threshold, String name) {

        if (!Double.isFinite(threshold) || threshold < 0.0 || threshold > 1.0) {
            throw new IllegalArgumentException(
                    name + " must be finite and between 0.0 and 1.0");
        }
    }
}
