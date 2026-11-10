package io.github.virajgadhe.cachemorph.performance;

import io.github.virajgadhe.cachemorph.workload.WorkloadProfile;

import java.util.Objects;
import java.util.Optional;

public final class PerformanceReport {

    private final long requestCount;
    private final long hitCount;
    private final long missCount;
    private final long evictionCount;

    private final long totalRequestProcessingNanos;
    private final long minimumRequestProcessingNanos;
    private final long maximumRequestProcessingNanos;

    private final long successfulSwitchCount;
    private final long failedSwitchCount;
    private final long totalSuccessfulSwitchingOverheadNanos;
    private final long totalFailedSwitchingOverheadNanos;

    // WorkloadProfile is immutable, so sharing the reference is safe.
    private final WorkloadProfile<?> latestWorkloadProfile;

    public PerformanceReport(
            long requestCount,
            long hitCount,
            long missCount,
            long evictionCount,
            long totalRequestProcessingNanos,
            long minimumRequestProcessingNanos,
            long maximumRequestProcessingNanos,
            long successfulSwitchCount,
            long failedSwitchCount,
            long totalSuccessfulSwitchingOverheadNanos,
            long totalFailedSwitchingOverheadNanos,
            Optional<? extends WorkloadProfile<?>> latestWorkloadProfile) {

        Objects.requireNonNull(
                latestWorkloadProfile,
                "Latest workload profile cannot be null");

        requireNonNegative(requestCount, "Request count");
        requireNonNegative(hitCount, "Hit count");
        requireNonNegative(missCount, "Miss count");
        requireNonNegative(evictionCount, "Eviction count");

        requireNonNegative(
                totalRequestProcessingNanos,
                "Total request processing time");

        requireNonNegative(
                minimumRequestProcessingNanos,
                "Minimum request processing time");

        requireNonNegative(
                maximumRequestProcessingNanos,
                "Maximum request processing time");

        requireNonNegative(successfulSwitchCount, "Successful switch count");
        requireNonNegative(failedSwitchCount, "Failed switch count");

        requireNonNegative(
                totalSuccessfulSwitchingOverheadNanos,
                "Total successful switching overhead");

        requireNonNegative(
                totalFailedSwitchingOverheadNanos,
                "Total failed switching overhead");

        // Hits and misses represent GET requests, so together
        // they cannot exceed the total request count.
        if (hitCount > requestCount || missCount > requestCount - hitCount) {
            throw new IllegalArgumentException(
                    "Hit and miss counts cannot exceed the request count");
        }

        validateRequestTiming(
                requestCount,
                totalRequestProcessingNanos,
                minimumRequestProcessingNanos,
                maximumRequestProcessingNanos);

        if (successfulSwitchCount == 0
                && totalSuccessfulSwitchingOverheadNanos != 0) {

            throw new IllegalArgumentException(
                    "Successful switching overhead requires a successful switch");
        }

        if (failedSwitchCount == 0
                && totalFailedSwitchingOverheadNanos != 0) {

            throw new IllegalArgumentException(
                    "Failed switching overhead requires a failed switch");
        }

        this.requestCount = requestCount;
        this.hitCount = hitCount;
        this.missCount = missCount;
        this.evictionCount = evictionCount;

        this.totalRequestProcessingNanos = totalRequestProcessingNanos;
        this.minimumRequestProcessingNanos = minimumRequestProcessingNanos;
        this.maximumRequestProcessingNanos = maximumRequestProcessingNanos;

        this.successfulSwitchCount = successfulSwitchCount;
        this.failedSwitchCount = failedSwitchCount;

        this.totalSuccessfulSwitchingOverheadNanos = totalSuccessfulSwitchingOverheadNanos;

        this.totalFailedSwitchingOverheadNanos = totalFailedSwitchingOverheadNanos;

        this.latestWorkloadProfile = latestWorkloadProfile.orElse(null);
    }

    public long getRequestCount() {
        return requestCount;
    }

    public long getHitCount() {
        return hitCount;
    }

    public long getMissCount() {
        return missCount;
    }

    // Hit ratio is calculated using GET requests only.
    public double getHitRatio() {

        long readRequests = hitCount + missCount;

        if (readRequests == 0) {
            return 0.0;
        }

        return (double) hitCount / readRequests;
    }

    public long getEvictionCount() {
        return evictionCount;
    }

    public long getTotalRequestProcessingNanos() {
        return totalRequestProcessingNanos;
    }

    public double getAverageRequestProcessingNanos() {

        if (requestCount == 0) {
            return 0.0;
        }

        return (double) totalRequestProcessingNanos / requestCount;
    }

    public long getMinimumRequestProcessingNanos() {
        return minimumRequestProcessingNanos;
    }

    public long getMaximumRequestProcessingNanos() {
        return maximumRequestProcessingNanos;
    }

    public long getSuccessfulSwitchCount() {
        return successfulSwitchCount;
    }

    public long getFailedSwitchCount() {
        return failedSwitchCount;
    }

    public long getTotalSuccessfulSwitchingOverheadNanos() {
        return totalSuccessfulSwitchingOverheadNanos;
    }

    public long getTotalFailedSwitchingOverheadNanos() {
        return totalFailedSwitchingOverheadNanos;
    }

    public double getAverageSuccessfulSwitchingOverheadNanos() {

        if (successfulSwitchCount == 0) {
            return 0.0;
        }

        return (double) totalSuccessfulSwitchingOverheadNanos
                / successfulSwitchCount;
    }

    public Optional<WorkloadProfile<?>> getLatestWorkloadProfile() {
        return Optional.ofNullable(latestWorkloadProfile);
    }

    private static void validateRequestTiming(
            long requestCount,
            long totalNanos,
            long minimumNanos,
            long maximumNanos) {

        if (requestCount == 0) {

            if (totalNanos != 0 || minimumNanos != 0 || maximumNanos != 0) {
                throw new IllegalArgumentException(
                        "Processing times must be zero when there are no requests");
            }

            return;
        }

        if (minimumNanos > maximumNanos) {
            throw new IllegalArgumentException(
                    "Minimum processing time cannot exceed the maximum");
        }

        if (maximumNanos > totalNanos) {
            throw new IllegalArgumentException(
                    "Maximum processing time cannot exceed the total");
        }

        if (requestCount == 1) {

            if (minimumNanos != totalNanos || maximumNanos != totalNanos) {
                throw new IllegalArgumentException(
                        "For one request, minimum and maximum must equal the total");
            }

            return;
        }

        if (minimumNanos == maximumNanos) {

            if (totalNanos / requestCount != minimumNanos
                    || totalNanos % requestCount != 0) {

                throw new IllegalArgumentException(
                        "Processing times are inconsistent with the request count");
            }

            return;
        }

        long otherRequestCount = requestCount - 1;

        long minimumRequiredAverage = (totalNanos - maximumNanos) / otherRequestCount;

        if (minimumNanos > minimumRequiredAverage) {
            throw new IllegalArgumentException(
                    "Total processing time is too small for the reported minimum and maximum");
        }

        long remainingNanos = totalNanos - minimumNanos;

        long maximumRequiredAverage = remainingNanos / otherRequestCount;

        if (remainingNanos % otherRequestCount != 0) {
            maximumRequiredAverage++;
        }

        if (maximumNanos < maximumRequiredAverage) {
            throw new IllegalArgumentException(
                    "Total processing time is too large for the reported minimum and maximum");
        }
    }

    private static void requireNonNegative(long value, String name) {

        if (value < 0) {
            throw new IllegalArgumentException(
                    name + " cannot be negative");
        }
    }
}
