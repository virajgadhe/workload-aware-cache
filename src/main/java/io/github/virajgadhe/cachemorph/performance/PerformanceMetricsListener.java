package io.github.virajgadhe.cachemorph.performance;

import io.github.virajgadhe.cachemorph.cache.CacheEvent;
import io.github.virajgadhe.cachemorph.cache.ReplacementPolicyType;

/**
 * Receives performance measurements from a cache after an operation finishes.
 *
 * Callers must provide non-null arguments and non-negative durations and
 * counts.
 */
public interface PerformanceMetricsListener {

    /** Listener that ignores every measurement. */
    PerformanceMetricsListener NO_OP = new PerformanceMetricsListener() {

        @Override
        public void onRequestCompleted(
                CacheEvent<?> event,
                long durationNanos,
                long evictionCount) {
        }

        @Override
        public void onPolicySwitchCompleted(
                ReplacementPolicyType previousPolicy,
                ReplacementPolicyType newPolicy,
                long durationNanos) {
        }

        @Override
        public void onPolicySwitchFailed(
                ReplacementPolicyType previousPolicy,
                ReplacementPolicyType attemptedPolicy,
                long durationNanos) {
        }
    };

    /**
     * A GET or PUT request has completed.
     *
     * @param event         the event published for the operation
     * @param durationNanos elapsed time including synchronous event listeners
     * @param evictionCount the cumulative eviction count after the request
     */
    void onRequestCompleted(
            CacheEvent<?> event,
            long durationNanos,
            long evictionCount);

    /**
     * A policy switch completed and the new policy is now active.
     *
     * @param previousPolicy the policy active before the switch
     * @param newPolicy      the newly activated policy
     * @param durationNanos  time taken to complete the switch
     */
    void onPolicySwitchCompleted(
            ReplacementPolicyType previousPolicy,
            ReplacementPolicyType newPolicy,
            long durationNanos);

    /**
     * A policy switch failed and the previous policy remains active.
     *
     * @param previousPolicy  the policy active before the switch
     * @param attemptedPolicy the policy that failed to activate
     * @param durationNanos   time spent attempting the switch
     */
    void onPolicySwitchFailed(
            ReplacementPolicyType previousPolicy,
            ReplacementPolicyType attemptedPolicy,
            long durationNanos);
}
