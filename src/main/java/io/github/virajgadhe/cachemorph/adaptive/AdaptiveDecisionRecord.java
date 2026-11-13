package io.github.virajgadhe.cachemorph.adaptive;

import io.github.virajgadhe.cachemorph.cache.ReplacementPolicyType;
import io.github.virajgadhe.cachemorph.workload.WorkloadClassification;

import java.util.Objects;
import java.util.Optional;

public record AdaptiveDecisionRecord(
        long eventSequence,
        WorkloadClassification classification,
        Optional<ReplacementPolicyType> recommendedPolicy,
        int consecutiveRecommendationCount,
        Action action,
        ReplacementPolicyType activePolicyBefore,
        ReplacementPolicyType activePolicyAfter,
        long switchingDurationNanos,
        String explanation,
        Optional<String> failureType,
        Optional<String> failureMessage) {

    public enum Action {
        RETAINED,
        DEFERRED,
        SWITCHED,
        FAILED,
        NO_CANDIDATE
    }

    public AdaptiveDecisionRecord {
        if (eventSequence <= 0) {
            throw new IllegalArgumentException("Event sequence must be positive");
        }

        Objects.requireNonNull(classification);
        Objects.requireNonNull(recommendedPolicy);
        Objects.requireNonNull(action);
        Objects.requireNonNull(activePolicyBefore);
        Objects.requireNonNull(activePolicyAfter);
        Objects.requireNonNull(explanation);
        Objects.requireNonNull(failureType);
        Objects.requireNonNull(failureMessage);

        if (consecutiveRecommendationCount < 0 || switchingDurationNanos < 0) {
            throw new IllegalArgumentException("Counts and durations cannot be negative");
        }

        if (action == Action.FAILED && failureType.isEmpty()) {
            throw new IllegalArgumentException("Failed decisions require a failure type");
        }
    }
}
