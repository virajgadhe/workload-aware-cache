package io.github.virajgadhe.cachemorph.performance;

import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class PerformanceReportTest {

    @Test
    void emptyReportContainsZeroMetrics() {

        PerformanceReport report = createReport(
                0, 0, 0, 0,
                0, 0, 0,
                0, 0, 0, 0);

        assertEquals(0, report.getRequestCount());
        assertEquals(0, report.getHitCount());
        assertEquals(0, report.getMissCount());
        assertEquals(0, report.getEvictionCount());

        assertEquals(0, report.getTotalRequestProcessingNanos());
        assertEquals(0, report.getMinimumRequestProcessingNanos());
        assertEquals(0, report.getMaximumRequestProcessingNanos());

        assertEquals(0.0, report.getHitRatio());
        assertEquals(0.0, report.getAverageRequestProcessingNanos());

        assertEquals(0, report.getSuccessfulSwitchCount());
        assertEquals(0, report.getFailedSwitchCount());

        assertEquals(0, report.getTotalSuccessfulSwitchingOverheadNanos());
        assertEquals(0, report.getTotalFailedSwitchingOverheadNanos());

        assertEquals(0.0, report.getAverageSuccessfulSwitchingOverheadNanos());

        assertTrue(report.getLatestWorkloadProfile().isEmpty());
    }

    @Test
    void requestMetricsAreReturnedCorrectly() {

        PerformanceReport report = createReport(
                3, 1, 1, 2,
                600, 100, 300,
                0, 0, 0, 0);

        assertEquals(3, report.getRequestCount());
        assertEquals(1, report.getHitCount());
        assertEquals(1, report.getMissCount());
        assertEquals(2, report.getEvictionCount());

        assertEquals(600, report.getTotalRequestProcessingNanos());
        assertEquals(100, report.getMinimumRequestProcessingNanos());
        assertEquals(300, report.getMaximumRequestProcessingNanos());

        assertEquals(200.0, report.getAverageRequestProcessingNanos(), 0.000001);
    }

    @Test
    void hitRatioUsesOnlyGetRequests() {

        PerformanceReport report = createReport(
                4, 2, 1, 0,
                400, 50, 150,
                0, 0, 0, 0);

        assertEquals(2.0 / 3.0, report.getHitRatio(), 0.000001);
    }

    @Test
    void hitRatioIsZeroWhenThereAreNoGetRequests() {

        PerformanceReport report = createReport(
                2, 0, 0, 0,
                200, 50, 150,
                0, 0, 0, 0);

        assertEquals(0.0, report.getHitRatio());
    }

    @Test
    void successfulSwitchMetricsAreReturnedCorrectly() {

        PerformanceReport report = createReport(
                0, 0, 0, 0,
                0, 0, 0,
                2, 0, 4000, 0);

        assertEquals(2, report.getSuccessfulSwitchCount());

        assertEquals(
                4000,
                report.getTotalSuccessfulSwitchingOverheadNanos());

        assertEquals(
                2000.0,
                report.getAverageSuccessfulSwitchingOverheadNanos(),
                0.000001);
    }

    @Test
    void failedSwitchMetricsAreReturnedCorrectly() {

        PerformanceReport report = createReport(
                0, 0, 0, 0,
                0, 0, 0,
                0, 2, 0, 3000);

        assertEquals(2, report.getFailedSwitchCount());

        assertEquals(
                3000,
                report.getTotalFailedSwitchingOverheadNanos());
    }

    @Test
    void negativeRequestCountIsRejected() {

        assertThrows(
                IllegalArgumentException.class,
                () -> createReport(
                        -1, 0, 0, 0,
                        0, 0, 0,
                        0, 0, 0, 0));
    }

    @Test
    void hitAndMissCountsCannotExceedRequestCount() {

        assertThrows(
                IllegalArgumentException.class,
                () -> createReport(
                        3, 2, 2, 0,
                        300, 50, 150,
                        0, 0, 0, 0));
    }

    @Test
    void processingTimesMustBeZeroWhenThereAreNoRequests() {

        assertThrows(
                IllegalArgumentException.class,
                () -> createReport(
                        0, 0, 0, 0,
                        100, 50, 100,
                        0, 0, 0, 0));
    }

    @Test
    void minimumProcessingTimeCannotExceedMaximum() {

        assertThrows(
                IllegalArgumentException.class,
                () -> createReport(
                        2, 1, 1, 0,
                        100, 80, 40,
                        0, 0, 0, 0));
    }

    @Test
    void maximumProcessingTimeCannotExceedTotal() {

        assertThrows(
                IllegalArgumentException.class,
                () -> createReport(
                        2, 1, 1, 0,
                        100, 20, 120,
                        0, 0, 0, 0));
    }

    @Test
    void impossibleMinimumAndMaximumCombinationIsRejected() {

        assertThrows(
                IllegalArgumentException.class,
                () -> createReport(
                        10, 5, 5, 0,
                        20, 2, 3,
                        0, 0, 0, 0));
    }

    @Test
    void impossibleUpperTimingCombinationIsRejected() {

        assertThrows(
                IllegalArgumentException.class,
                () -> createReport(
                        3, 2, 1, 0,
                        29, 5, 10,
                        0, 0, 0, 0));
    }

    @Test
    void singleRequestRequiresMinimumAndMaximumToEqualTotal() {

        assertThrows(
                IllegalArgumentException.class,
                () -> createReport(
                        1, 1, 0, 0,
                        100, 50, 100,
                        0, 0, 0, 0));
    }

    @Test
    void equalMinimumAndMaximumRequireConsistentTotal() {

        assertThrows(
                IllegalArgumentException.class,
                () -> createReport(
                        3, 2, 1, 0,
                        31, 10, 10,
                        0, 0, 0, 0));
    }

    @Test
    void switchingOverheadRequiresCorrespondingSwitchCount() {

        assertThrows(
                IllegalArgumentException.class,
                () -> createReport(
                        0, 0, 0, 0,
                        0, 0, 0,
                        0, 0, 100, 0));

        assertThrows(
                IllegalArgumentException.class,
                () -> createReport(
                        0, 0, 0, 0,
                        0, 0, 0,
                        0, 0, 0, 100));
    }

    @Test
    void nullWorkloadProfileOptionalIsRejected() {

        assertThrows(
                NullPointerException.class,
                () -> new PerformanceReport(
                        0, 0, 0, 0,
                        0, 0, 0,
                        0, 0, 0, 0,
                        null));
    }

    private static PerformanceReport createReport(
            long requestCount,
            long hitCount,
            long missCount,
            long evictionCount,
            long totalProcessingNanos,
            long minimumProcessingNanos,
            long maximumProcessingNanos,
            long successfulSwitchCount,
            long failedSwitchCount,
            long successfulSwitchNanos,
            long failedSwitchNanos) {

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
                successfulSwitchNanos,
                failedSwitchNanos,
                Optional.empty());
    }
}
