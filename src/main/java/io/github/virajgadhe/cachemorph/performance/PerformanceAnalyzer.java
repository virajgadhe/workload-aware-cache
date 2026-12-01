package io.github.virajgadhe.cachemorph.performance;

import io.github.virajgadhe.cachemorph.cache.CacheEvent;
import io.github.virajgadhe.cachemorph.cache.ReplacementPolicyType;
import io.github.virajgadhe.cachemorph.workload.WorkloadProfile;

import java.util.Objects;
import java.util.Optional;

public final class PerformanceAnalyzer implements PerformanceMetricsListener {

    private long requestCount;
    private long hitCount;
    private long missCount;
    private long evictionCount;

    private long totalProcessingNanos;
    private long minimumProcessingNanos;
    private long maximumProcessingNanos;

    private long successfulSwitchCount;
    private long failedSwitchCount;
    private long totalSuccessfulSwitchNanos;
    private long totalFailedSwitchNanos;

    private WorkloadProfile<?> latestWorkloadProfile;

    @Override
    public void onRequestCompleted(
            CacheEvent<?> event,
            long durationNanos,
            long evictionCount) {

        Objects.requireNonNull(event, "Event cannot be null");

        requireNonNegative(durationNanos, "Request duration");
        requireNonNegative(evictionCount, "Eviction count");

        if (evictionCount < this.evictionCount) {
            throw new IllegalArgumentException(
                    "Eviction count cannot decrease");
        }

        // Calculate all updated values before modifying the current state.
        long updatedRequestCount = checkedAdd(
                requestCount, 1, "Request count");

        long updatedHitCount = hitCount;
        long updatedMissCount = missCount;

        if (event.outcome() == CacheEvent.Outcome.HIT) {
            updatedHitCount = checkedAdd(hitCount, 1, "Hit count");
        } else if (event.outcome() == CacheEvent.Outcome.MISS) {
            updatedMissCount = checkedAdd(missCount, 1, "Miss count");
        }

        long updatedTotalProcessingNanos = checkedAdd(
                totalProcessingNanos,
                durationNanos,
                "Total request processing time");

        long updatedMinimumProcessingNanos;
        long updatedMaximumProcessingNanos;

        if (requestCount == 0) {
            updatedMinimumProcessingNanos = durationNanos;
            updatedMaximumProcessingNanos = durationNanos;
        } else {
            updatedMinimumProcessingNanos = Math.min(minimumProcessingNanos, durationNanos);

            updatedMaximumProcessingNanos = Math.max(maximumProcessingNanos, durationNanos);
        }

        // All validation and arithmetic have succeeded.
        requestCount = updatedRequestCount;
        hitCount = updatedHitCount;
        missCount = updatedMissCount;
        this.evictionCount = evictionCount;

        totalProcessingNanos = updatedTotalProcessingNanos;
        minimumProcessingNanos = updatedMinimumProcessingNanos;
        maximumProcessingNanos = updatedMaximumProcessingNanos;
    }

    @Override
    public void onPolicySwitchCompleted(
            ReplacementPolicyType previousPolicy,
            ReplacementPolicyType newPolicy,
            long durationNanos) {

        validateSwitch(previousPolicy, newPolicy, durationNanos);

        long updatedSuccessfulSwitchCount = checkedAdd(
                successfulSwitchCount,
                1,
                "Successful switch count");

        long updatedSuccessfulSwitchNanos = checkedAdd(
                totalSuccessfulSwitchNanos,
                durationNanos,
                "Total successful switching overhead");

        successfulSwitchCount = updatedSuccessfulSwitchCount;
        totalSuccessfulSwitchNanos = updatedSuccessfulSwitchNanos;
    }

    @Override
    public void onPolicySwitchFailed(
            ReplacementPolicyType previousPolicy,
            ReplacementPolicyType attemptedPolicy,
            long durationNanos) {

        validateSwitch(previousPolicy, attemptedPolicy, durationNanos);

        long updatedFailedSwitchCount = checkedAdd(
                failedSwitchCount,
                1,
                "Failed switch count");

        long updatedFailedSwitchNanos = checkedAdd(
                totalFailedSwitchNanos,
                durationNanos,
                "Total failed switching overhead");

        failedSwitchCount = updatedFailedSwitchCount;
        totalFailedSwitchNanos = updatedFailedSwitchNanos;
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

    public long getTotalRequestProcessingNanos() {
        return totalProcessingNanos;
    }

    public void recordWorkloadProfile(WorkloadProfile<?> profile) {

        latestWorkloadProfile = Objects.requireNonNull(
                profile,
                "Workload profile cannot be null");
    }

    public PerformanceReport getCurrentReport() {

        return new PerformanceReport(
                requestCount,
                hitCount,
                missCount,
                evictionCount,
                totalProcessingNanos,
                minimumProcessingNanos,
                maximumProcessingNanos,
                successfulSwitchCount,
                failedSwitchCount,
                totalSuccessfulSwitchNanos,
                totalFailedSwitchNanos,
                Optional.ofNullable(latestWorkloadProfile));
    }

    private static void validateSwitch(
            ReplacementPolicyType previousPolicy,
            ReplacementPolicyType targetPolicy,
            long durationNanos) {

        Objects.requireNonNull(
                previousPolicy,
                "Previous policy cannot be null");

        Objects.requireNonNull(
                targetPolicy,
                "Target policy cannot be null");

        requireNonNegative(durationNanos, "Switch duration");
    }

    private static void requireNonNegative(long value, String name) {

        if (value < 0) {
            throw new IllegalArgumentException(
                    name + " cannot be negative");
        }
    }

    private static long checkedAdd(long total, long amount, String name) {

        try {
            return Math.addExact(total, amount);
        } catch (ArithmeticException exception) {
            throw new IllegalStateException(
                    name + " exceeds the supported numeric range",
                    exception);
        }
    }
}
