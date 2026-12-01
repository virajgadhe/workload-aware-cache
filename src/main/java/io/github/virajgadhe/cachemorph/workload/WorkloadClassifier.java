package io.github.virajgadhe.cachemorph.workload;

import io.github.virajgadhe.cachemorph.workload.WorkloadClassification.FrequencyDistribution;
import io.github.virajgadhe.cachemorph.workload.WorkloadClassification.OperationMix;

import java.util.Objects;

public final class WorkloadClassifier {

    public <K> WorkloadClassification classify(WorkloadProfile<K> profile) {

        Objects.requireNonNull(profile, "Profile cannot be null");

        OperationMix operationMix = classifyOperationMix(profile);

        ClassificationFeatures features = describeFrequencyDistribution(profile);

        return new WorkloadClassification(
                operationMix,
                features.distribution(),
                profile.getReuseRate(),
                features.concentration());
    }

    private <K> OperationMix classifyOperationMix(WorkloadProfile<K> profile) {

        if (profile.getRequestCount() == 0) {
            return OperationMix.NO_DATA;
        }

        if (profile.getReadCount() > profile.getWriteCount()) {
            return OperationMix.READ_DOMINANT;
        }

        if (profile.getWriteCount() > profile.getReadCount()) {
            return OperationMix.WRITE_DOMINANT;
        }

        return OperationMix.BALANCED;
    }

    /**
     * Inspects the key frequencies once, producing both the distribution
     * category and the normalized Herfindahl-Hirschman concentration.
     *
     * Concentration = (HHI - 1/U) / (1 - 1/U)
     * HHI = sum((frequency / requestCount)^2)
     */
    private <K> ClassificationFeatures describeFrequencyDistribution(
            WorkloadProfile<K> profile) {

        if (profile.getRequestCount() == 0) {
            return new ClassificationFeatures(
                    FrequencyDistribution.NO_DATA,
                    0.0);
        }

        int uniqueKeyCount = profile.getUniqueKeyCount();

        if (uniqueKeyCount == 1) {
            return new ClassificationFeatures(
                    FrequencyDistribution.SINGLE_KEY,
                    1.0);
        }

        double requestCount = profile.getRequestCount();
        double hhi = 0.0;
        boolean uniform = true;
        Long firstFrequency = null;

        for (Long frequency : profile.getKeyFrequencies().values()) {

            if (firstFrequency == null) {
                firstFrequency = frequency;
            } else if (!firstFrequency.equals(frequency)) {
                uniform = false;
            }

            double share = frequency / requestCount;
            hhi += share * share;
        }

        if (uniform) {
            return new ClassificationFeatures(
                    FrequencyDistribution.UNIFORM,
                    0.0);
        }

        double minimumHhi = 1.0 / uniqueKeyCount;
        double concentration = (hhi - minimumHhi) / (1.0 - minimumHhi);

        return new ClassificationFeatures(
                FrequencyDistribution.NON_UNIFORM,
                clampToUnitInterval(concentration));
    }

    // Keeps floating-point rounding errors within the valid range.

    private static double clampToUnitInterval(double value) {
        return Math.max(0.0, Math.min(1.0, value));
    }

    private record ClassificationFeatures(
            FrequencyDistribution distribution,
            double concentration) {
    }
}
