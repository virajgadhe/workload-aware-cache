package io.github.virajgadhe.cachemorph.workload;

import io.github.virajgadhe.cachemorph.workload.WorkloadClassification.FrequencyDistribution;
import io.github.virajgadhe.cachemorph.workload.WorkloadClassification.OperationMix;

import java.util.Objects;

public final class WorkloadClassifier {

    public <K> WorkloadClassification classify(WorkloadProfile<K> profile) {

        Objects.requireNonNull(profile, "Profile cannot be null");

        OperationMix operationMix = classifyOperationMix(profile);

        FrequencyDistribution frequencyDistribution = classifyFrequencyDistribution(profile);

        double frequencyConcentration = calculateFrequencyConcentration(
                profile,
                frequencyDistribution);

        return new WorkloadClassification(
                operationMix,
                frequencyDistribution,
                profile.getReuseRate(),
                frequencyConcentration);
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

    private <K> FrequencyDistribution classifyFrequencyDistribution(
            WorkloadProfile<K> profile) {

        if (profile.getRequestCount() == 0) {
            return FrequencyDistribution.NO_DATA;
        }

        if (profile.getUniqueKeyCount() == 1) {
            return FrequencyDistribution.SINGLE_KEY;
        }

        Long firstFrequency = null;

        for (Long frequency : profile.getKeyFrequencies().values()) {

            if (firstFrequency == null) {
                firstFrequency = frequency;
            } else if (!firstFrequency.equals(frequency)) {
                return FrequencyDistribution.NON_UNIFORM;
            }
        }

        return FrequencyDistribution.UNIFORM;
    }

    private <K> double calculateFrequencyConcentration(
            WorkloadProfile<K> profile,
            FrequencyDistribution distribution) {

        return switch (distribution) {
            case NO_DATA, UNIFORM -> 0.0;
            case SINGLE_KEY -> 1.0;
            case NON_UNIFORM -> calculateNormalizedHhi(profile);
        };
    }

    /**
     * Calculates normalized frequency concentration using the
     * Herfindahl-Hirschman Index (HHI).
     *
     * Concentration = (HHI - 1/U) / (1 - 1/U)
     *
     * HHI = sum((frequency / requestCount)^2)
     *
     * @return a concentration score between 0.0 and 1.0
     */
    private <K> double calculateNormalizedHhi(WorkloadProfile<K> profile) {

        double requestCount = profile.getRequestCount();
        double uniqueKeyCount = profile.getUniqueKeyCount();

        double hhi = 0.0;

        for (Long frequency : profile.getKeyFrequencies().values()) {

            double share = frequency / requestCount;

            hhi += share * share;
        }

        double minimumHhi = 1.0 / uniqueKeyCount;

        double concentration = (hhi - minimumHhi) / (1.0 - minimumHhi);

        return clampToUnitInterval(concentration);
    }

    // Keeps floating-point rounding errors within the valid range.

    private static double clampToUnitInterval(double value) {
        return Math.max(0.0, Math.min(1.0, value));
    }
}
