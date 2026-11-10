package io.github.virajgadhe.cachemorph.workload;

import java.util.Objects;

public final class WorkloadClassification {

    public enum OperationMix {
        NO_DATA,
        READ_DOMINANT,
        WRITE_DOMINANT,
        BALANCED
    }

    public enum FrequencyDistribution {
        NO_DATA,
        SINGLE_KEY,
        UNIFORM,
        NON_UNIFORM
    }

    private final OperationMix operationMix;
    private final FrequencyDistribution frequencyDistribution;
    private final double reuseRate;
    private final double frequencyConcentration;

    public WorkloadClassification(
            OperationMix operationMix,
            FrequencyDistribution frequencyDistribution,
            double reuseRate,
            double frequencyConcentration) {

        this.operationMix = Objects.requireNonNull(
                operationMix,
                "Operation mix cannot be null");

        this.frequencyDistribution = Objects.requireNonNull(
                frequencyDistribution,
                "Frequency distribution cannot be null");

        requireWithinUnitInterval(reuseRate, "Reuse rate");
        requireWithinUnitInterval(
                frequencyConcentration,
                "Frequency concentration");

        validateClassificationConsistency(
                operationMix,
                frequencyDistribution,
                reuseRate,
                frequencyConcentration);

        this.reuseRate = reuseRate;
        this.frequencyConcentration = frequencyConcentration;
    }

    public OperationMix getOperationMix() {
        return operationMix;
    }

    public FrequencyDistribution getFrequencyDistribution() {
        return frequencyDistribution;
    }

    public double getReuseRate() {
        return reuseRate;
    }

    public double getFrequencyConcentration() {
        return frequencyConcentration;
    }

    private static void validateClassificationConsistency(
            OperationMix operationMix,
            FrequencyDistribution frequencyDistribution,
            double reuseRate,
            double frequencyConcentration) {

        boolean noOperationData = operationMix == OperationMix.NO_DATA;
        boolean noFrequencyData = frequencyDistribution == FrequencyDistribution.NO_DATA;

        if (noOperationData != noFrequencyData) {
            throw new IllegalArgumentException(
                    "Both classifications must indicate no data together");
        }

        switch (frequencyDistribution) {

            case NO_DATA -> {
                if (reuseRate != 0.0 || frequencyConcentration != 0.0) {
                    throw new IllegalArgumentException(
                            "An empty workload must have zero reuse rate "
                                    + "and frequency concentration");
                }
            }

            case SINGLE_KEY -> {
                if (frequencyConcentration != 1.0) {
                    throw new IllegalArgumentException(
                            "A single-key workload must have full frequency concentration");
                }
            }

            case UNIFORM -> {
                if (frequencyConcentration != 0.0) {
                    throw new IllegalArgumentException(
                            "A uniform workload must have zero frequency concentration");
                }
            }

            case NON_UNIFORM -> {
                // Concentration is allowed anywhere in [0.0, 1.0].
                // Extremely small differences may disappear due to floating-point precision.
            }
        }
    }

    private static void requireWithinUnitInterval(double value, String name) {

        if (!Double.isFinite(value)) {
            throw new IllegalArgumentException(
                    name + " must be a finite number");
        }

        if (value < 0.0 || value > 1.0) {
            throw new IllegalArgumentException(
                    name + " must be between 0.0 and 1.0");
        }
    }
}
