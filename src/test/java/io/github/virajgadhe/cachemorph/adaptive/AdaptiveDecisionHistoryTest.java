package io.github.virajgadhe.cachemorph.adaptive;

import io.github.virajgadhe.cachemorph.cache.CacheEngine;
import io.github.virajgadhe.cachemorph.cache.FifoPolicy;
import io.github.virajgadhe.cachemorph.cache.ReplacementPolicyType;
import io.github.virajgadhe.cachemorph.workload.WorkloadClassification;
import io.github.virajgadhe.cachemorph.workload.WorkloadClassification.FrequencyDistribution;
import io.github.virajgadhe.cachemorph.workload.WorkloadClassification.OperationMix;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AdaptiveDecisionHistoryTest {

    @Test
    void recordsNoCandidateRetainedDeferredAndSwitchedActions() {

        CacheEngine<String, Integer> engine = new CacheEngine<>(3, new FifoPolicy<>());

        AdaptiveController<String, Integer> controller = new AdaptiveController<>(
                engine,
                new AdaptiveControllerConfig(0.50, 0.50, 3),
                true);

        controller.evaluate(noData(), 1);
        controller.evaluate(fifo(), 2);
        controller.evaluate(lru(), 3);
        controller.evaluate(lru(), 4);
        controller.evaluate(lru(), 5);

        List<AdaptiveDecisionRecord> history = controller.getDecisionHistory();

        assertEquals(5, history.size());

        assertEquals(
                AdaptiveDecisionRecord.Action.NO_CANDIDATE,
                history.get(0).action());

        assertEquals(
                AdaptiveDecisionRecord.Action.RETAINED,
                history.get(1).action());

        assertEquals(
                AdaptiveDecisionRecord.Action.DEFERRED,
                history.get(2).action());

        assertEquals(1, history.get(2).consecutiveRecommendationCount());

        assertEquals(
                AdaptiveDecisionRecord.Action.DEFERRED,
                history.get(3).action());

        assertEquals(2, history.get(3).consecutiveRecommendationCount());

        AdaptiveDecisionRecord switched = history.get(4);

        assertEquals(
                AdaptiveDecisionRecord.Action.SWITCHED,
                switched.action());

        assertEquals(3, switched.consecutiveRecommendationCount());
        assertEquals(ReplacementPolicyType.FIFO, switched.activePolicyBefore());
        assertEquals(ReplacementPolicyType.LRU, switched.activePolicyAfter());
        assertEquals(ReplacementPolicyType.LRU, engine.getActivePolicyType());
        assertTrue(switched.switchingDurationNanos() >= 0);
        assertTrue(switched.explanation().contains("switch succeeded"));
    }

    @Test
    void decisionHistoryIsDisabledByDefault() {

        CacheEngine<String, Integer> engine = new CacheEngine<>(3, new FifoPolicy<>());

        AdaptiveController<String, Integer> controller = new AdaptiveController<>(
                engine,
                new AdaptiveControllerConfig());

        controller.evaluate(lru(), 1);

        assertTrue(controller.getDecisionHistory().isEmpty());
    }

    @Test
    void tracingDisabledStillSwitchesPolicyWithoutRecordingHistory() {

        CacheEngine<String, Integer> engine = new CacheEngine<>(3, new FifoPolicy<>());

        AdaptiveController<String, Integer> controller = new AdaptiveController<>(
                engine,
                new AdaptiveControllerConfig(
                        0.50, 0.50, 1, 0.02, 2, 0, 0, 0.05));

        controller.evaluate(lru(), 1);

        assertEquals(ReplacementPolicyType.LRU, engine.getActivePolicyType());
        assertTrue(controller.getDecisionHistory().isEmpty());
    }

    @Test
    void recordsFailedPolicyTransitionAndResetsPendingCount() {

        CacheEngine<String, Integer> engine = new CacheEngine<>(3, new FifoPolicy<>());

        AdaptiveController<String, Integer> controller = new AdaptiveController<>(
                engine,
                new AdaptiveControllerConfig(0.50, 0.50, 3),
                true,
                policy -> {
                    throw new IllegalStateException(
                            "Simulated policy creation failure");
                });

        controller.evaluate(lru(), 1);
        controller.evaluate(lru(), 2);

        IllegalStateException failure = org.junit.jupiter.api.Assertions.assertThrows(
                IllegalStateException.class,
                () -> controller.evaluate(lru(), 3));

        assertEquals(
                "Simulated policy creation failure",
                failure.getMessage());

        var history = controller.getDecisionHistory();
        var decision = history.get(2);

        assertEquals(3, history.size());
        assertEquals(
                AdaptiveDecisionRecord.Action.FAILED,
                decision.action());

        assertEquals(3, decision.consecutiveRecommendationCount());
        assertEquals(ReplacementPolicyType.FIFO, decision.activePolicyBefore());
        assertEquals(ReplacementPolicyType.FIFO, decision.activePolicyAfter());
        assertEquals(
                IllegalStateException.class.getName(),
                decision.failureType().orElseThrow());
    }

    private WorkloadClassification noData() {
        return new WorkloadClassification(
                OperationMix.NO_DATA,
                FrequencyDistribution.NO_DATA,
                0.0,
                0.0);
    }

    private WorkloadClassification fifo() {
        return new WorkloadClassification(
                OperationMix.BALANCED,
                FrequencyDistribution.UNIFORM,
                0.0,
                0.0);
    }

    private WorkloadClassification lru() {
        return new WorkloadClassification(
                OperationMix.READ_DOMINANT,
                FrequencyDistribution.NON_UNIFORM,
                0.70,
                0.25);
    }
}
