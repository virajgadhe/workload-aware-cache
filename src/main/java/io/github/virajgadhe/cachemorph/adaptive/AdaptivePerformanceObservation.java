package io.github.virajgadhe.cachemorph.adaptive;

/**
 * Performance observed between two controller evaluations.
 *
 * <p>The interval counters attribute hit/miss behaviour to the policy that
 * was active during that interval. They are deliberately kept separate from
 * {@code WorkloadClassification}: a workload feature describes the request
 * pattern, while this observation describes how the active policy actually
 * performed.</p>
 */
public record AdaptivePerformanceObservation(
        long intervalRequestCount,
        long intervalReadCount,
        long intervalHitCount,
        long totalProcessingNanos,
        double averageRequestProcessingNanos) {

    private static final AdaptivePerformanceObservation NONE =
            new AdaptivePerformanceObservation(0, 0, 0, 0, 0.0);

    public AdaptivePerformanceObservation {
        requireNonNegative(intervalRequestCount, "Interval request count");
        requireNonNegative(intervalReadCount, "Interval read count");
        requireNonNegative(intervalHitCount, "Interval hit count");
        requireNonNegative(totalProcessingNanos, "Total processing time");

        if (intervalHitCount > intervalReadCount
                || intervalReadCount > intervalRequestCount) {
            throw new IllegalArgumentException(
                    "Interval hits cannot exceed reads, and reads cannot exceed requests");
        }

        if (!Double.isFinite(averageRequestProcessingNanos)
                || averageRequestProcessingNanos < 0.0) {
            throw new IllegalArgumentException(
                    "Average request processing time must be finite and non-negative");
        }
    }

    public static AdaptivePerformanceObservation none() {
        return NONE;
    }

    public boolean hasReadData() {
        return intervalReadCount > 0;
    }

    public double getIntervalHitRatio() {

        if (intervalReadCount == 0) {
            return 0.0;
        }

        return (double) intervalHitCount / intervalReadCount;
    }

    private static void requireNonNegative(long value, String name) {

        if (value < 0) {
            throw new IllegalArgumentException(name + " cannot be negative");
        }
    }
}
