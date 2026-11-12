package io.github.virajgadhe.cachemorph.workload;

import io.github.virajgadhe.cachemorph.workload.WorkloadClassification.FrequencyDistribution;
import io.github.virajgadhe.cachemorph.workload.WorkloadClassification.OperationMix;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;

import static org.junit.jupiter.api.Assertions.*;

class WorkloadClassificationTest {

    @Test
    void exposesProvidedValues() {
        WorkloadClassification classification = new WorkloadClassification(
                OperationMix.READ_DOMINANT,
                FrequencyDistribution.NON_UNIFORM,
                0.4,
                0.25);

        assertEquals(OperationMix.READ_DOMINANT, classification.getOperationMix());
        assertEquals(
                FrequencyDistribution.NON_UNIFORM,
                classification.getFrequencyDistribution());
        assertEquals(0.4, classification.getReuseRate());
        assertEquals(0.25, classification.getFrequencyConcentration());
    }

    @Test
    void acceptsBoundaryMetricValues() {
        WorkloadClassification lowest = new WorkloadClassification(
                OperationMix.NO_DATA,
                FrequencyDistribution.NO_DATA,
                0.0,
                0.0);

        WorkloadClassification highest = new WorkloadClassification(
                OperationMix.BALANCED,
                FrequencyDistribution.SINGLE_KEY,
                1.0,
                1.0);

        assertEquals(0.0, lowest.getReuseRate());
        assertEquals(0.0, lowest.getFrequencyConcentration());
        assertEquals(1.0, highest.getReuseRate());
        assertEquals(1.0, highest.getFrequencyConcentration());
    }

    @Test
    void acceptsNonUniformDistributionWithZeroConcentration() {
        // Small frequency differences may disappear due to floating-point rounding.
        WorkloadClassification classification = new WorkloadClassification(
                OperationMix.READ_DOMINANT,
                FrequencyDistribution.NON_UNIFORM,
                0.5,
                0.0);

        assertEquals(0.0, classification.getFrequencyConcentration());
    }

    @Test
    void rejectsNullOperationMix() {
        assertThrows(
                NullPointerException.class,
                () -> new WorkloadClassification(
                        null,
                        FrequencyDistribution.UNIFORM,
                        0.5,
                        0.0));
    }

    @Test
    void rejectsNullFrequencyDistribution() {
        assertThrows(
                NullPointerException.class,
                () -> new WorkloadClassification(
                        OperationMix.BALANCED,
                        null,
                        0.5,
                        0.0));
    }

    @Test
    void rejectsNaNMetrics() {
        assertThrows(
                IllegalArgumentException.class,
                () -> classificationWith(Double.NaN, 0.5));

        assertThrows(
                IllegalArgumentException.class,
                () -> classificationWith(0.5, Double.NaN));
    }

    @Test
    void rejectsInfiniteMetrics() {
        assertThrows(
                IllegalArgumentException.class,
                () -> classificationWith(Double.POSITIVE_INFINITY, 0.5));

        assertThrows(
                IllegalArgumentException.class,
                () -> classificationWith(Double.NEGATIVE_INFINITY, 0.5));

        assertThrows(
                IllegalArgumentException.class,
                () -> classificationWith(0.5, Double.POSITIVE_INFINITY));

        assertThrows(
                IllegalArgumentException.class,
                () -> classificationWith(0.5, Double.NEGATIVE_INFINITY));
    }

    @Test
    void rejectsReuseRateOutsideUnitInterval() {
        assertThrows(
                IllegalArgumentException.class,
                () -> classificationWith(-0.0001, 0.5));

        assertThrows(
                IllegalArgumentException.class,
                () -> classificationWith(1.0001, 0.5));
    }

    @Test
    void rejectsFrequencyConcentrationOutsideUnitInterval() {
        assertThrows(
                IllegalArgumentException.class,
                () -> classificationWith(0.5, -0.0001));

        assertThrows(
                IllegalArgumentException.class,
                () -> classificationWith(0.5, 1.0001));
    }

    @Test
    void rejectsNoDataOperationMixWithAvailableFrequencyData() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new WorkloadClassification(
                        OperationMix.NO_DATA,
                        FrequencyDistribution.SINGLE_KEY,
                        0.0,
                        1.0));
    }

    @Test
    void rejectsAvailableOperationMixWithNoFrequencyData() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new WorkloadClassification(
                        OperationMix.READ_DOMINANT,
                        FrequencyDistribution.NO_DATA,
                        0.0,
                        0.0));
    }

    @Test
    void rejectsNonZeroMetricsForEmptyWorkload() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new WorkloadClassification(
                        OperationMix.NO_DATA,
                        FrequencyDistribution.NO_DATA,
                        0.1,
                        0.0));

        assertThrows(
                IllegalArgumentException.class,
                () -> new WorkloadClassification(
                        OperationMix.NO_DATA,
                        FrequencyDistribution.NO_DATA,
                        0.0,
                        0.1));
    }

    @Test
    void rejectsSingleKeyDistributionWithoutFullConcentration() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new WorkloadClassification(
                        OperationMix.READ_DOMINANT,
                        FrequencyDistribution.SINGLE_KEY,
                        0.5,
                        0.5));
    }

    @Test
    void rejectsUniformDistributionWithNonZeroConcentration() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new WorkloadClassification(
                        OperationMix.BALANCED,
                        FrequencyDistribution.UNIFORM,
                        0.5,
                        0.8));
    }

    @Test
    void allFieldsAreFinal() {
        for (Field field : WorkloadClassification.class.getDeclaredFields()) {

            if (field.isSynthetic()) {
                continue;
            }

            assertTrue(
                    Modifier.isFinal(field.getModifiers()),
                    field.getName() + " must be final");
        }
    }

    private WorkloadClassification classificationWith(
            double reuseRate,
            double frequencyConcentration) {

        return new WorkloadClassification(
                OperationMix.BALANCED,
                FrequencyDistribution.NON_UNIFORM,
                reuseRate,
                frequencyConcentration);
    }
}
