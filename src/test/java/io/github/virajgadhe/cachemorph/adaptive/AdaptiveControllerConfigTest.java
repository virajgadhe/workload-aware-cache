package io.github.virajgadhe.cachemorph.adaptive;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class AdaptiveControllerConfigTest {

    @Test
    void defaultConfigurationUsesExpectedValues() {
        AdaptiveControllerConfig config = new AdaptiveControllerConfig();

        assertEquals(0.08, config.getLfuConcentrationThreshold());
        assertEquals(0.75, config.getLruReuseRateThreshold());
        assertEquals(3, config.getRequiredConsecutiveEvaluations());
        assertEquals(0.02, config.getHysteresisMargin());
        assertEquals(4, config.getCooldownEvaluations());
        assertEquals(1, config.getMinimumEvictionsPerEvaluation());
    }

    @Test
    void acceptsCustomConfiguration() {
        AdaptiveControllerConfig config = new AdaptiveControllerConfig(
                0.65, 0.40, 5, 0.04, 2, 3);

        assertEquals(0.65, config.getLfuConcentrationThreshold());
        assertEquals(0.40, config.getLruReuseRateThreshold());
        assertEquals(5, config.getRequiredConsecutiveEvaluations());
        assertEquals(0.04, config.getHysteresisMargin());
        assertEquals(2, config.getCooldownEvaluations());
        assertEquals(3, config.getMinimumEvictionsPerEvaluation());
    }

    @Test
    void acceptsThresholdBoundaryValues() {
        AdaptiveControllerConfig config = new AdaptiveControllerConfig(0.0, 1.0, 1);

        assertEquals(0.0, config.getLfuConcentrationThreshold());
        assertEquals(1.0, config.getLruReuseRateThreshold());
        assertEquals(1, config.getRequiredConsecutiveEvaluations());
    }

    @Test
    void rejectsNegativeLfuThreshold() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new AdaptiveControllerConfig(-0.01, 0.5, 3));
    }

    @Test
    void rejectsLfuThresholdAboveOne() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new AdaptiveControllerConfig(1.01, 0.5, 3));
    }

    @Test
    void rejectsNegativeLruThreshold() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new AdaptiveControllerConfig(0.5, -0.01, 3));
    }

    @Test
    void rejectsLruThresholdAboveOne() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new AdaptiveControllerConfig(0.5, 1.01, 3));
    }

    @Test
    void rejectsNaNThresholds() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new AdaptiveControllerConfig(Double.NaN, 0.5, 3));

        assertThrows(
                IllegalArgumentException.class,
                () -> new AdaptiveControllerConfig(0.5, Double.NaN, 3));
    }

    @Test
    void rejectsInfiniteThresholds() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new AdaptiveControllerConfig(
                        Double.POSITIVE_INFINITY, 0.5, 3));

        assertThrows(
                IllegalArgumentException.class,
                () -> new AdaptiveControllerConfig(
                        0.5, Double.NEGATIVE_INFINITY, 3));
    }

    @Test
    void rejectsNegativeHysteresisMargin() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new AdaptiveControllerConfig(
                        0.5, 0.5, 1, -0.01, 0, 0));
    }

    @Test
    void rejectsHysteresisMarginAboveOne() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new AdaptiveControllerConfig(
                        0.5, 0.5, 1, 1.01, 0, 0));
    }

    @Test
    void rejectsNegativeCooldownEvaluations() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new AdaptiveControllerConfig(
                        0.5, 0.5, 1, 0.0, -1, 0));
    }

    @Test
    void rejectsNegativeMinimumEvictions() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new AdaptiveControllerConfig(
                        0.5, 0.5, 1, 0.0, 0, -1));
    }

    @Test
    void rejectsZeroConsecutiveEvaluations() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new AdaptiveControllerConfig(0.5, 0.5, 0));
    }

    @Test
    void rejectsNegativeConsecutiveEvaluations() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new AdaptiveControllerConfig(0.5, 0.5, -1));
    }

    @Test
    void configurationValuesRemainUnchanged() {
        AdaptiveControllerConfig config = new AdaptiveControllerConfig(
                0.6, 0.4, 4, 0.03, 1, 2);

        assertEquals(0.6, config.getLfuConcentrationThreshold());
        assertEquals(0.4, config.getLruReuseRateThreshold());
        assertEquals(4, config.getRequiredConsecutiveEvaluations());
        assertEquals(0.03, config.getHysteresisMargin());
        assertEquals(1, config.getCooldownEvaluations());
        assertEquals(2, config.getMinimumEvictionsPerEvaluation());
    }
}
