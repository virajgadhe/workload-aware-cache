package io.github.virajgadhe.cachemorph.adaptive;

import io.github.virajgadhe.cachemorph.cache.CacheEngine;
import io.github.virajgadhe.cachemorph.cache.CacheEntry;
import io.github.virajgadhe.cachemorph.cache.FifoPolicy;
import io.github.virajgadhe.cachemorph.cache.LruPolicy;
import io.github.virajgadhe.cachemorph.cache.ReplacementPolicy;
import io.github.virajgadhe.cachemorph.cache.ReplacementPolicyType;
import io.github.virajgadhe.cachemorph.workload.WorkloadClassification;
import io.github.virajgadhe.cachemorph.workload.WorkloadClassification.FrequencyDistribution;
import io.github.virajgadhe.cachemorph.workload.WorkloadClassification.OperationMix;

import org.junit.jupiter.api.Test;

import java.util.Collection;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class AdaptiveControllerTest {

    @Test
    void constructorRejectsNullCacheEngine() {
        assertThrows(
                NullPointerException.class,
                () -> new AdaptiveController<String, Integer>(
                        null,
                        new AdaptiveControllerConfig()));
    }

    @Test
    void constructorRejectsNullConfiguration() {
        CacheEngine<String, Integer> cache = new CacheEngine<>(3, new FifoPolicy<>());

        assertThrows(
                NullPointerException.class,
                () -> new AdaptiveController<String, Integer>(
                        cache,
                        null));
    }

    @Test
    void evaluateRejectsNullClassification() {
        CacheEngine<String, Integer> cache = new CacheEngine<>(3, new FifoPolicy<>());

        AdaptiveController<String, Integer> controller = new AdaptiveController<>(
                cache,
                new AdaptiveControllerConfig());

        assertThrows(
                NullPointerException.class,
                () -> controller.evaluate(null));
    }

    @Test
    void emptyWorkloadDoesNotSwitchPolicy() {
        CacheEngine<String, Integer> cache = new CacheEngine<>(3, new FifoPolicy<>());

        AdaptiveController<String, Integer> controller = controller(cache, 1);

        Optional<ReplacementPolicyType> result = controller.evaluate(emptyClassification());

        assertTrue(result.isEmpty());
        assertEquals(ReplacementPolicyType.FIFO, cache.getActivePolicyType());
    }

    @Test
    void highFrequencyConcentrationSelectsLfu() {
        CacheEngine<String, Integer> cache = new CacheEngine<>(3, new FifoPolicy<>());

        AdaptiveController<String, Integer> controller = controller(cache, 1);

        Optional<ReplacementPolicyType> result = controller.evaluate(lfuClassification());

        assertEquals(Optional.of(ReplacementPolicyType.LFU), result);
        assertEquals(ReplacementPolicyType.LFU, cache.getActivePolicyType());
    }

    @Test
    void highReuseRateWithLowerConcentrationSelectsLru() {
        CacheEngine<String, Integer> cache = new CacheEngine<>(3, new FifoPolicy<>());

        AdaptiveController<String, Integer> controller = controller(cache, 1);

        Optional<ReplacementPolicyType> result = controller.evaluate(lruClassification());

        assertEquals(Optional.of(ReplacementPolicyType.LRU), result);
        assertEquals(ReplacementPolicyType.LRU, cache.getActivePolicyType());
    }

    @Test
    void lowReuseAndConcentrationSelectsFifo() {
        CacheEngine<String, Integer> cache = new CacheEngine<>(3, new LruPolicy<>());

        AdaptiveController<String, Integer> controller = controller(cache, 1);

        Optional<ReplacementPolicyType> result = controller.evaluate(fifoClassification());

        assertEquals(Optional.of(ReplacementPolicyType.FIFO), result);
        assertEquals(ReplacementPolicyType.FIFO, cache.getActivePolicyType());
    }

    @Test
    void lfuHasPriorityWhenBothThresholdsAreSatisfied() {
        CacheEngine<String, Integer> cache = new CacheEngine<>(3, new FifoPolicy<>());

        AdaptiveController<String, Integer> controller = controller(cache, 1);

        WorkloadClassification classification = classification(
                OperationMix.READ_DOMINANT,
                FrequencyDistribution.NON_UNIFORM,
                0.80,
                0.60);

        Optional<ReplacementPolicyType> result = controller.evaluate(classification);

        assertEquals(Optional.of(ReplacementPolicyType.LFU), result);
        assertEquals(ReplacementPolicyType.LFU, cache.getActivePolicyType());
    }

    @Test
    void concentrationThresholdUsesGreaterThanOrEqualComparison() {
        CacheEngine<String, Integer> cache = new CacheEngine<>(3, new FifoPolicy<>());

        AdaptiveControllerConfig config = new AdaptiveControllerConfig(
                0.60, 0.50, 1, 0.02, 2, 0, 0, 0.05);

        AdaptiveController<String, Integer> controller = new AdaptiveController<>(cache, config);

        WorkloadClassification classification = classification(
                OperationMix.READ_DOMINANT,
                FrequencyDistribution.NON_UNIFORM,
                0.20,
                0.60);

        assertEquals(
                Optional.of(ReplacementPolicyType.LFU),
                controller.evaluate(classification));
    }

    @Test
    void reuseThresholdUsesGreaterThanOrEqualComparison() {
        CacheEngine<String, Integer> cache = new CacheEngine<>(3, new FifoPolicy<>());

        AdaptiveControllerConfig config = new AdaptiveControllerConfig(
                0.60, 0.40, 1, 0.02, 2, 0, 0, 0.05);

        AdaptiveController<String, Integer> controller = new AdaptiveController<>(cache, config);

        WorkloadClassification classification = classification(
                OperationMix.READ_DOMINANT,
                FrequencyDistribution.NON_UNIFORM,
                0.40,
                0.30);

        assertEquals(
                Optional.of(ReplacementPolicyType.LRU),
                controller.evaluate(classification));
    }

    @Test
    void doesNotSwitchBeforeRequiredEvaluations() {
        CacheEngine<String, Integer> cache = new CacheEngine<>(3, new FifoPolicy<>());

        AdaptiveController<String, Integer> controller = controller(cache, 3);

        assertTrue(controller.evaluate(lruClassification()).isEmpty());
        assertTrue(controller.evaluate(lruClassification()).isEmpty());

        assertEquals(ReplacementPolicyType.FIFO, cache.getActivePolicyType());
    }

    @Test
    void switchesExactlyAtRequiredEvaluationCount() {
        CacheEngine<String, Integer> cache = new CacheEngine<>(3, new FifoPolicy<>());

        AdaptiveController<String, Integer> controller = controller(cache, 3);

        assertTrue(controller.evaluate(lruClassification()).isEmpty());
        assertTrue(controller.evaluate(lruClassification()).isEmpty());

        Optional<ReplacementPolicyType> result = controller.evaluate(lruClassification());

        assertEquals(Optional.of(ReplacementPolicyType.LRU), result);
        assertEquals(ReplacementPolicyType.LRU, cache.getActivePolicyType());
    }

    @Test
    void changedRecommendationResetsConsecutiveCount() {
        CacheEngine<String, Integer> cache = new CacheEngine<>(3, new FifoPolicy<>());

        AdaptiveController<String, Integer> controller = controller(cache, 3);

        controller.evaluate(lruClassification());

        controller.evaluate(lfuClassification());
        controller.evaluate(lfuClassification());

        // Two LFU recommendations after the change are not enough.
        assertEquals(ReplacementPolicyType.FIFO, cache.getActivePolicyType());

        Optional<ReplacementPolicyType> result = controller.evaluate(lfuClassification());

        assertEquals(Optional.of(ReplacementPolicyType.LFU), result);
        assertEquals(ReplacementPolicyType.LFU, cache.getActivePolicyType());
    }

    @Test
    void recommendationMatchingActivePolicyResetsPendingCount() {
        CacheEngine<String, Integer> cache = new CacheEngine<>(3, new FifoPolicy<>());

        AdaptiveController<String, Integer> controller = controller(cache, 3);

        controller.evaluate(lruClassification());

        // FIFO is already active, so this recommendation resets the pending LRU.
        controller.evaluate(fifoClassification());

        controller.evaluate(lruClassification());
        controller.evaluate(lruClassification());

        assertEquals(ReplacementPolicyType.FIFO, cache.getActivePolicyType());

        Optional<ReplacementPolicyType> result = controller.evaluate(lruClassification());

        assertEquals(Optional.of(ReplacementPolicyType.LRU), result);
    }

    @Test
    void emptyWorkloadResetsPendingRecommendation() {
        CacheEngine<String, Integer> cache = new CacheEngine<>(3, new FifoPolicy<>());

        AdaptiveController<String, Integer> controller = controller(cache, 3);

        controller.evaluate(lruClassification());

        controller.evaluate(emptyClassification());

        controller.evaluate(lruClassification());
        controller.evaluate(lruClassification());

        assertEquals(ReplacementPolicyType.FIFO, cache.getActivePolicyType());

        Optional<ReplacementPolicyType> result = controller.evaluate(lruClassification());

        assertEquals(Optional.of(ReplacementPolicyType.LRU), result);
    }

    @Test
    void doesNotSwitchWhenRecommendedPolicyIsAlreadyActive() {
        CacheEngine<String, Integer> cache = new CacheEngine<>(3, new LruPolicy<>());

        AdaptiveController<String, Integer> controller = controller(cache, 1);

        Optional<ReplacementPolicyType> result = controller.evaluate(lruClassification());

        assertTrue(result.isEmpty());
        assertEquals(ReplacementPolicyType.LRU, cache.getActivePolicyType());
    }

    @Test
    void successfulSwitchPreservesExistingCacheEntries() {
        CacheEngine<String, Integer> cache = new CacheEngine<>(3, new FifoPolicy<>());

        cache.put("A", 10);
        cache.put("B", 20);
        cache.put("C", 30);

        // Increase A's frequency so LFU should retain it.
        cache.get("A");
        cache.get("A");

        AdaptiveController<String, Integer> controller = controller(cache, 1);

        Optional<ReplacementPolicyType> result = controller.evaluate(lfuClassification());

        assertEquals(Optional.of(ReplacementPolicyType.LFU), result);

        assertEquals(3, cache.size());
        assertTrue(cache.containsKey("A"));
        assertTrue(cache.containsKey("B"));
        assertTrue(cache.containsKey("C"));

        assertEquals(ReplacementPolicyType.LFU, cache.getActivePolicyType());

        // Verify that the rebuilt LFU policy uses preserved access metadata.
        cache.put("D", 40);

        assertTrue(cache.containsKey("A"));
        assertFalse(cache.containsKey("B"));
        assertTrue(cache.containsKey("C"));
        assertTrue(cache.containsKey("D"));
    }

    @Test
    void successfulSwitchAllowsSubsequentPolicyAdaptation() {
        CacheEngine<String, Integer> cache = new CacheEngine<>(3, new FifoPolicy<>());

        AdaptiveController<String, Integer> controller = controller(cache, 2);

        assertTrue(controller.evaluate(lfuClassification()).isEmpty());

        assertEquals(
                Optional.of(ReplacementPolicyType.LFU),
                controller.evaluate(lfuClassification()));

        // A new recommendation must go through its own stability period.
        assertTrue(controller.evaluate(lruClassification()).isEmpty());
        assertEquals(ReplacementPolicyType.LFU, cache.getActivePolicyType());

        assertEquals(
                Optional.of(ReplacementPolicyType.LRU),
                controller.evaluate(lruClassification()));

        assertEquals(ReplacementPolicyType.LRU, cache.getActivePolicyType());
    }

    @Test
    void observedPerformanceCanOverrideFeaturePreferenceAndRecover() {
        CacheEngine<String, Integer> cache = new CacheEngine<>(3, new FifoPolicy<>());

        AdaptiveController<String, Integer> controller = new AdaptiveController<>(
                cache,
                new AdaptiveControllerConfig(
                        0.50, 0.50, 1, 0.05, 1, 0, 0, 0.05));

        assertEquals(
                Optional.of(ReplacementPolicyType.LRU),
                controller.evaluate(
                        lruClassification(),
                        observation(10, 10, 10, 1_000_000, 1_000),
                        1));

        // The LRU policy performs badly in the same workload regime, while
        // FIFO's observed hit ratio is much higher. Performance evidence must
        // override the still-LRU-looking workload features.
        Optional<ReplacementPolicyType> result = controller.evaluate(
                lruClassification(),
                observation(10, 10, 2, 2_000_000, 1_000_000),
                2);

        assertEquals(Optional.of(ReplacementPolicyType.FIFO), result);
        assertEquals(ReplacementPolicyType.FIFO, cache.getActivePolicyType());
    }

    @Test
    void reliableActivePolicyIsNotReplacedWithoutEvidenceOrDegradation() {
        CacheEngine<String, Integer> cache = new CacheEngine<>(3, new FifoPolicy<>());

        AdaptiveController<String, Integer> controller = new AdaptiveController<>(
                cache,
                new AdaptiveControllerConfig(
                        0.50, 0.50, 1, 0.05, 1, 0, 0, 0.05));

        WorkloadClassification borderline = classification(
                OperationMix.READ_DOMINANT,
                FrequencyDistribution.NON_UNIFORM,
                0.0,
                0.50);

        assertTrue(controller.evaluate(
                borderline,
                observation(10, 10, 10, 1_000_000, 1_000),
                1).isEmpty());

        assertEquals(ReplacementPolicyType.FIFO, cache.getActivePolicyType());

        // A clear drop in the active policy's hit ratio justifies exploring
        // the feature-preferred LFU candidate.
        assertEquals(
                Optional.of(ReplacementPolicyType.LFU),
                controller.evaluate(
                        borderline,
                        observation(10, 10, 2, 2_000_000, 1_000),
                        2));
    }

    @Test
    void cooldownDefersSwitchingUntilEnoughEvaluationsHavePassed() {
        CacheEngine<String, Integer> cache = new CacheEngine<>(3, new FifoPolicy<>());

        AdaptiveController<String, Integer> controller = new AdaptiveController<>(
                cache,
                new AdaptiveControllerConfig(
                        0.50, 0.50, 1, 0.05, 2, 2, 0, 0.05));

        assertTrue(controller.evaluate(
                lruClassification(),
                observation(10, 10, 5, 1_000_000, 1_000),
                1).isEmpty());

        assertEquals(ReplacementPolicyType.FIFO, cache.getActivePolicyType());

        assertEquals(
                Optional.of(ReplacementPolicyType.LRU),
                controller.evaluate(
                        lruClassification(),
                        observation(10, 10, 5, 2_000_000, 1_000),
                        2));
    }

    @Test
    void switchingOverheadBudgetSuppressesFurtherExpensiveSwitches() {
        CacheEngine<String, Integer> cache = new CacheEngine<>(3, new FifoPolicy<>());

        AdaptiveController<String, Integer> controller = new AdaptiveController<>(
                cache,
                new AdaptiveControllerConfig(
                        0.50, 0.50, 1, 0.05, 1, 0, 0, 0.05),
                false,
                policyType -> switch (policyType) {
                    case FIFO -> new FifoPolicy<>();
                    case LRU -> new LruPolicy<>();
                    case LFU -> new SlowRebuildPolicy();
                });

        assertEquals(
                Optional.of(ReplacementPolicyType.LFU),
                controller.evaluate(
                        lfuClassification(),
                        observation(10, 10, 10, 1_000_000, 1_000),
                        1));

        // Cooldown is neutralized by the large average processing time, but
        // the measured rebuild cost is far above the 5% switching budget.
        assertTrue(controller.evaluate(
                lruClassification(),
                observation(10_000, 10_000, 9_000, 1_000, 1_000_000),
                2).isEmpty());

        assertEquals(ReplacementPolicyType.LFU, cache.getActivePolicyType());
    }

    @Test
    void stableWorkloadDoesNotSwitchRepeatedly() {
        CacheEngine<String, Integer> cache = new CacheEngine<>(3, new LruPolicy<>());

        AdaptiveController<String, Integer> controller = new AdaptiveController<>(
                cache,
                new AdaptiveControllerConfig(
                        0.50, 0.50, 1, 0.05, 1, 0, 0, 0.05));

        for (int evaluation = 1; evaluation <= 5; evaluation++) {
            assertTrue(controller.evaluate(
                    lruClassification(),
                    observation(10, 10, 9, 1_000_000L * evaluation, 1_000),
                    evaluation).isEmpty());
        }

        assertEquals(ReplacementPolicyType.LRU, cache.getActivePolicyType());
    }

    private AdaptivePerformanceObservation observation(
            long requests,
            long reads,
            long hits,
            long totalProcessingNanos,
            double averageRequestProcessingNanos) {

        return new AdaptivePerformanceObservation(
                requests,
                reads,
                hits,
                totalProcessingNanos,
                averageRequestProcessingNanos);
    }

    private AdaptiveController<String, Integer> controller(
            CacheEngine<String, Integer> cache,
            int requiredEvaluations) {

        AdaptiveControllerConfig config = new AdaptiveControllerConfig(
                0.50, 0.50, requiredEvaluations, 0.02, 2, 0, 0, 0.05);

        return new AdaptiveController<>(cache, config);
    }

    private WorkloadClassification emptyClassification() {
        return classification(
                OperationMix.NO_DATA,
                FrequencyDistribution.NO_DATA,
                0.0,
                0.0);
    }

    private WorkloadClassification lfuClassification() {
        return classification(
                OperationMix.READ_DOMINANT,
                FrequencyDistribution.NON_UNIFORM,
                0.70,
                0.60);
    }

    private WorkloadClassification lruClassification() {
        return classification(
                OperationMix.READ_DOMINANT,
                FrequencyDistribution.NON_UNIFORM,
                0.70,
                0.25);
    }

    private WorkloadClassification fifoClassification() {
        return classification(
                OperationMix.BALANCED,
                FrequencyDistribution.UNIFORM,
                0.0,
                0.0);
    }

    private WorkloadClassification classification(
            OperationMix operationMix,
            FrequencyDistribution distribution,
            double reuseRate,
            double concentration) {

        return new WorkloadClassification(
                operationMix,
                distribution,
                reuseRate,
                concentration);
    }

    private static final class SlowRebuildPolicy
            implements ReplacementPolicy<String, Integer> {

        @Override
        public ReplacementPolicyType getType() {
            return ReplacementPolicyType.LFU;
        }

        @Override
        public void onInsert(CacheEntry<String, Integer> entry) {
        }

        @Override
        public void onAccess(CacheEntry<String, Integer> entry) {
        }

        @Override
        public void onRemove(CacheEntry<String, Integer> entry) {
        }

        @Override
        public Optional<CacheEntry<String, Integer>> selectVictim() {
            return Optional.empty();
        }

        @Override
        public void rebuild(Collection<CacheEntry<String, Integer>> entries) {
            try {
                Thread.sleep(2);
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
            }
        }
    }
}
