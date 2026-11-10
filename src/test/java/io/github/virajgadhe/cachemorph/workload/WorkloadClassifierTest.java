package io.github.virajgadhe.cachemorph.workload;

import io.github.virajgadhe.cachemorph.cache.CacheEvent;
import io.github.virajgadhe.cachemorph.workload.WorkloadClassification.FrequencyDistribution;
import io.github.virajgadhe.cachemorph.workload.WorkloadClassification.OperationMix;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class WorkloadClassifierTest {

    private final WorkloadClassifier classifier = new WorkloadClassifier();

    // ---------- Operation mix ----------

    @Test
    void emptyWorkloadHasNoOperationMix() {
        WorkloadClassification result = classifier.classify(emptyProfile());

        assertEquals(OperationMix.NO_DATA, result.getOperationMix());
    }

    @Test
    void classifiesReadDominantWorkload() {
        WorkloadProfile<String> profile = profile(3, 1, Map.of("A", 2L, "B", 2L));

        assertEquals(
                OperationMix.READ_DOMINANT,
                classifier.classify(profile).getOperationMix());
    }

    @Test
    void singleReadIsReadDominant() {
        WorkloadProfile<String> profile = profile(1, 0, Map.of("A", 1L));

        assertEquals(
                OperationMix.READ_DOMINANT,
                classifier.classify(profile).getOperationMix());
    }

    @Test
    void classifiesWriteDominantWorkload() {
        WorkloadProfile<String> profile = profile(1, 3, Map.of("A", 2L, "B", 2L));

        assertEquals(
                OperationMix.WRITE_DOMINANT,
                classifier.classify(profile).getOperationMix());
    }

    @Test
    void singleWriteIsWriteDominant() {
        WorkloadProfile<String> profile = profile(0, 1, Map.of("A", 1L));

        assertEquals(
                OperationMix.WRITE_DOMINANT,
                classifier.classify(profile).getOperationMix());
    }

    @Test
    void classifiesBalancedWorkload() {
        WorkloadProfile<String> profile = profile(2, 2, Map.of("A", 2L, "B", 2L));

        assertEquals(
                OperationMix.BALANCED,
                classifier.classify(profile).getOperationMix());
    }

    @Test
    void slightReadMajorityIsStillReadDominant() {
        // 51 reads against 49 writes: no percentage threshold is applied.
        WorkloadProfile<String> profile = profile(51, 49, Map.of("A", 100L));

        assertEquals(
                OperationMix.READ_DOMINANT,
                classifier.classify(profile).getOperationMix());
    }

    // ---------- Frequency distribution ----------

    @Test
    void emptyWorkloadHasNoFrequencyDistribution() {
        WorkloadClassification result = classifier.classify(emptyProfile());

        assertEquals(
                FrequencyDistribution.NO_DATA,
                result.getFrequencyDistribution());
    }

    @Test
    void classifiesSingleKeyWorkload() {
        WorkloadProfile<String> profile = profile(5, 0, Map.of("A", 5L));

        assertEquals(
                FrequencyDistribution.SINGLE_KEY,
                classifier.classify(profile).getFrequencyDistribution());
    }

    @Test
    void singleRequestIsSingleKey() {
        WorkloadProfile<String> profile = profile(1, 0, Map.of("A", 1L));

        assertEquals(
                FrequencyDistribution.SINGLE_KEY,
                classifier.classify(profile).getFrequencyDistribution());
    }

    @Test
    void classifiesEqualFrequenciesAsUniform() {
        WorkloadProfile<String> profile = profile(
                6, 0, Map.of("A", 2L, "B", 2L, "C", 2L));

        assertEquals(
                FrequencyDistribution.UNIFORM,
                classifier.classify(profile).getFrequencyDistribution());
    }

    @Test
    void keysThatAppearOnceEachAreUniform() {
        WorkloadProfile<String> profile = profile(
                3, 0, Map.of("A", 1L, "B", 1L, "C", 1L));

        assertEquals(
                FrequencyDistribution.UNIFORM,
                classifier.classify(profile).getFrequencyDistribution());
    }

    @Test
    void classifiesUnequalFrequenciesAsNonUniform() {
        WorkloadProfile<String> profile = profile(4, 0, Map.of("A", 3L, "B", 1L));

        assertEquals(
                FrequencyDistribution.NON_UNIFORM,
                classifier.classify(profile).getFrequencyDistribution());
    }

    @Test
    void oneDifferingFrequencyMakesDistributionNonUniform() {
        WorkloadProfile<String> profile = profile(
                7, 0, Map.of("A", 2L, "B", 2L, "C", 2L, "D", 1L));

        assertEquals(
                FrequencyDistribution.NON_UNIFORM,
                classifier.classify(profile).getFrequencyDistribution());
    }

    // ---------- Reuse rate ----------

    @Test
    void reuseRateMatchesProfileReuseRate() {
        WorkloadProfile<String> empty = emptyProfile();
        WorkloadProfile<String> single = profile(5, 0, Map.of("A", 5L));
        WorkloadProfile<String> uniform = profile(3, 0, Map.of("A", 1L, "B", 1L, "C", 1L));
        WorkloadProfile<String> uneven = profile(6, 4, Map.of("A", 8L, "B", 1L, "C", 1L));

        assertEquals(empty.getReuseRate(), classifier.classify(empty).getReuseRate());
        assertEquals(single.getReuseRate(), classifier.classify(single).getReuseRate());
        assertEquals(uniform.getReuseRate(), classifier.classify(uniform).getReuseRate());
        assertEquals(uneven.getReuseRate(), classifier.classify(uneven).getReuseRate());
    }

    @Test
    void reuseRateHasExpectedValue() {
        WorkloadProfile<String> profile = profile(6, 4, Map.of("A", 8L, "B", 1L, "C", 1L));

        // (10 requests - 3 unique keys) / 10 requests
        assertEquals(0.7, classifier.classify(profile).getReuseRate(), 1e-12);
    }

    // ---------- Frequency concentration ----------

    @Test
    void emptyWorkloadHasZeroConcentration() {
        assertEquals(
                0.0,
                classifier.classify(emptyProfile()).getFrequencyConcentration());
    }

    @Test
    void singleKeyWorkloadHasFullConcentration() {
        WorkloadProfile<String> profile = profile(5, 0, Map.of("A", 5L));

        assertEquals(
                1.0,
                classifier.classify(profile).getFrequencyConcentration());
    }

    @Test
    void uniformDistributionHasExactlyZeroConcentration() {
        for (int uniqueKeys = 2; uniqueKeys <= 50; uniqueKeys++) {
            for (long frequency = 1; frequency <= 7; frequency++) {

                Map<String, Long> frequencies = new HashMap<>();

                for (int key = 0; key < uniqueKeys; key++) {
                    frequencies.put("K" + key, frequency);
                }

                WorkloadProfile<String> profile = profile(
                        uniqueKeys * frequency, 0, frequencies);

                assertEquals(
                        0.0,
                        classifier.classify(profile).getFrequencyConcentration(),
                        "keys=" + uniqueKeys + ", frequency=" + frequency);
            }
        }
    }

    @Test
    void eightOneOneDistributionIsApproximatelyPointFourNine() {
        WorkloadProfile<String> profile = profile(
                10, 0, Map.of("A", 8L, "B", 1L, "C", 1L));

        // HHI = 0.64 + 0.01 + 0.01 = 0.66
        // Normalized concentration = (0.66 - 1/3) / (1 - 1/3) = 0.49
        assertEquals(
                0.49,
                classifier.classify(profile).getFrequencyConcentration(),
                1e-12);
    }

    @Test
    void twoKeyDistributionHasExpectedConcentration() {
        WorkloadProfile<String> profile = profile(4, 0, Map.of("A", 3L, "B", 1L));

        // HHI = 0.5625 + 0.0625 = 0.625
        // Normalized concentration = (0.625 - 0.5) / 0.5 = 0.25
        assertEquals(
                0.25,
                classifier.classify(profile).getFrequencyConcentration(),
                1e-12);
    }

    @Test
    void unevenDistributionsStayStrictlyBetweenZeroAndOne() {
        WorkloadProfile<String> twoKeys = profile(4, 0, Map.of("A", 3L, "B", 1L));
        WorkloadProfile<String> threeKeys = profile(10, 0, Map.of("A", 8L, "B", 1L, "C", 1L));
        WorkloadProfile<String> fourKeys = profile(7, 0, Map.of("A", 2L, "B", 2L, "C", 2L, "D", 1L));

        assertStrictlyBetweenZeroAndOne(
                classifier.classify(twoKeys).getFrequencyConcentration());
        assertStrictlyBetweenZeroAndOne(
                classifier.classify(threeKeys).getFrequencyConcentration());
        assertStrictlyBetweenZeroAndOne(
                classifier.classify(fourKeys).getFrequencyConcentration());
    }

    @Test
    void highlyConcentratedDistributionScoresHigherThanUniform() {
        WorkloadProfile<String> uniform = profile(
                100, 0, Map.of("A", 25L, "B", 25L, "C", 25L, "D", 25L));
        WorkloadProfile<String> concentrated = profile(
                100, 0, Map.of("A", 97L, "B", 1L, "C", 1L, "D", 1L));

        double uniformScore = classifier.classify(uniform).getFrequencyConcentration();
        double concentratedScore = classifier.classify(concentrated).getFrequencyConcentration();

        assertTrue(concentratedScore > uniformScore);
        assertTrue(concentratedScore > 0.9);
    }

    @Test
    void concentrationRisesAsOneKeyDominatesMore() {
        WorkloadProfile<String> mild = profile(10, 0, Map.of("A", 8L, "B", 1L, "C", 1L));
        WorkloadProfile<String> strong = profile(100, 0, Map.of("A", 98L, "B", 1L, "C", 1L));

        assertTrue(
                classifier.classify(strong).getFrequencyConcentration() > classifier.classify(mild)
                        .getFrequencyConcentration());
    }

    @Test
    void concentrationStaysWithinUnitIntervalForManyRandomDistributions() {
        Random random = new Random(12345);

        for (int trial = 0; trial < 2000; trial++) {

            int uniqueKeys = 2 + random.nextInt(199);
            Map<String, Long> frequencies = new HashMap<>();
            long total = 0;

            for (int key = 0; key < uniqueKeys; key++) {
                long frequency = 1 + random.nextInt(1000);
                frequencies.put("K" + key, frequency);
                total += frequency;
            }

            double concentration = classifier
                    .classify(profile(total, 0, frequencies))
                    .getFrequencyConcentration();

            assertTrue(Double.isFinite(concentration));
            assertTrue(
                    concentration >= 0.0 && concentration <= 1.0,
                    "trial " + trial + " produced " + concentration);
        }
    }

    @Test
    void nearlyUniformDistributionDoesNotGoOutsideUnitInterval() {
        WorkloadProfile<String> profile = profile(
                3_000_000_000_001L,
                0,
                Map.of(
                        "A", 1_000_000_000_001L,
                        "B", 1_000_000_000_000L,
                        "C", 1_000_000_000_000L));

        double concentration = classifier.classify(profile).getFrequencyConcentration();

        assertTrue(concentration >= 0.0 && concentration <= 1.0);
        assertEquals(0.0, concentration, 1e-9);
    }

    @Test
    void handlesFrequenciesNearLongMaxValueWithoutOverflow() {
        WorkloadProfile<String> profile = profile(
                Long.MAX_VALUE,
                0,
                Map.of("A", Long.MAX_VALUE - 1, "B", 1L));

        double concentration = classifier.classify(profile).getFrequencyConcentration();

        assertTrue(Double.isFinite(concentration));
        assertTrue(concentration >= 0.0 && concentration <= 1.0);
        assertEquals(1.0, concentration, 1e-9);
    }

    // ---------- Validation, statelessness and integration ----------

    @Test
    void rejectsNullProfile() {
        assertThrows(
                NullPointerException.class,
                () -> classifier.classify(null));
    }

    @Test
    void classificationDoesNotModifyProfile() {
        WorkloadProfile<String> profile = profile(6, 4, Map.of("A", 8L, "B", 1L, "C", 1L));

        classifier.classify(profile);

        assertEquals(10, profile.getRequestCount());
        assertEquals(6, profile.getReadCount());
        assertEquals(4, profile.getWriteCount());
        assertEquals(
                Map.of("A", 8L, "B", 1L, "C", 1L),
                profile.getKeyFrequencies());
    }

    @Test
    void classifierIsStatelessBetweenCalls() {
        WorkloadProfile<String> busy = profile(10, 0, Map.of("A", 8L, "B", 1L, "C", 1L));

        WorkloadClassification first = classifier.classify(busy);

        classifier.classify(profile(0, 5, Map.of("X", 5L)));

        WorkloadClassification second = classifier.classify(busy);

        assertEquals(first.getOperationMix(), second.getOperationMix());
        assertEquals(
                first.getFrequencyDistribution(),
                second.getFrequencyDistribution());
        assertEquals(first.getReuseRate(), second.getReuseRate());
        assertEquals(
                first.getFrequencyConcentration(),
                second.getFrequencyConcentration());

        assertEquals(
                OperationMix.NO_DATA,
                classifier.classify(emptyProfile()).getOperationMix());
    }

    @Test
    void classifiesProfileProducedByWorkloadAnalyzer() {
        WorkloadAnalyzer<String> analyzer = new WorkloadAnalyzer<>(4);

        analyzer.onEvent(event(1, CacheEvent.Operation.PUT, "A", CacheEvent.Outcome.INSERT));
        analyzer.onEvent(event(2, CacheEvent.Operation.GET, "A", CacheEvent.Outcome.HIT));
        analyzer.onEvent(event(3, CacheEvent.Operation.GET, "A", CacheEvent.Outcome.HIT));
        analyzer.onEvent(event(4, CacheEvent.Operation.GET, "B", CacheEvent.Outcome.MISS));

        // The fifth event evicts the PUT/INSERT from the window of four.
        analyzer.onEvent(event(5, CacheEvent.Operation.GET, "A", CacheEvent.Outcome.HIT));

        WorkloadClassification result = classifier.classify(analyzer.getCurrentProfile());

        // Window: GET/HIT A, GET/HIT A, GET/MISS B, GET/HIT A.
        // Frequencies: A=3, B=1.
        assertEquals(OperationMix.READ_DOMINANT, result.getOperationMix());
        assertEquals(
                FrequencyDistribution.NON_UNIFORM,
                result.getFrequencyDistribution());
        assertEquals(0.5, result.getReuseRate(), 1e-12);
        assertEquals(0.25, result.getFrequencyConcentration(), 1e-12);
    }

    // ---------- Helpers ----------

    private void assertStrictlyBetweenZeroAndOne(double value) {
        assertTrue(value > 0.0 && value < 1.0, "value was " + value);
    }

    private WorkloadProfile<String> emptyProfile() {
        return profile(0, 0, Map.of());
    }

    // Reads are modelled as hits and writes as inserts.
    // The classifier only looks at the operation mix and key frequencies.
    private WorkloadProfile<String> profile(
            long reads,
            long writes,
            Map<String, Long> keyFrequencies) {

        return new WorkloadProfile<>(
                reads + writes,
                reads,
                writes,
                reads,
                0,
                writes,
                0,
                keyFrequencies);
    }

    private CacheEvent<String> event(
            long sequence,
            CacheEvent.Operation operation,
            String key,
            CacheEvent.Outcome outcome) {

        return new CacheEvent<>(sequence, operation, key, outcome);
    }
}
