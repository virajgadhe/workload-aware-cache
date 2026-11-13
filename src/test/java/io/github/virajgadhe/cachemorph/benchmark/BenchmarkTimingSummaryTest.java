package io.github.virajgadhe.cachemorph.benchmark;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class BenchmarkTimingSummaryTest {

    @Test
    void calculatesTimingStatistics() {

        BenchmarkTimingSummary summary = new BenchmarkTimingSummary(
                List.of(9L, 1L, 5L, 3L, 7L));

        assertEquals(5, summary.getSampleCount());
        assertEquals(5.0, summary.getMeanExecutionTimeNanos());
        assertEquals(5.0, summary.getMedianExecutionTimeNanos());
        assertEquals(1L, summary.getMinimumExecutionTimeNanos());
        assertEquals(9L, summary.getMaximumExecutionTimeNanos());
    }

    @Test
    void calculatesMedianForEvenNumberOfSamples() {

        BenchmarkTimingSummary summary = new BenchmarkTimingSummary(
                List.of(1L, 3L, 5L, 7L));

        assertEquals(4.0, summary.getMedianExecutionTimeNanos());
    }

    @Test
    void keepsSamplesImmutable() {

        BenchmarkTimingSummary summary = new BenchmarkTimingSummary(
                List.of(10L, 20L, 30L));

        assertThrows(
                UnsupportedOperationException.class,
                () -> summary.getExecutionTimeSamplesNanos().add(40L));
    }

    @Test
    void rejectsInvalidSamples() {

        assertThrows(
                IllegalArgumentException.class,
                () -> new BenchmarkTimingSummary(List.of()));

        assertThrows(
                IllegalArgumentException.class,
                () -> new BenchmarkTimingSummary(List.of(10L, -1L)));
    }
}
