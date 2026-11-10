package io.github.virajgadhe.cachemorph.performance;

import io.github.virajgadhe.cachemorph.cache.CacheEvent;
import io.github.virajgadhe.cachemorph.cache.ReplacementPolicyType;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PerformanceAnalyzerTest {

    @Test
    void initialReportContainsZeroMetrics() {

        PerformanceAnalyzer analyzer = new PerformanceAnalyzer();

        PerformanceReport report = analyzer.getCurrentReport();

        assertEquals(0, report.getRequestCount());
        assertEquals(0, report.getHitCount());
        assertEquals(0, report.getMissCount());
        assertEquals(0, report.getEvictionCount());

        assertEquals(0, report.getTotalRequestProcessingNanos());
        assertEquals(0, report.getMinimumRequestProcessingNanos());
        assertEquals(0, report.getMaximumRequestProcessingNanos());
        assertEquals(0.0, report.getAverageRequestProcessingNanos());

        assertEquals(0.0, report.getHitRatio());

        assertEquals(0, report.getSuccessfulSwitchCount());
        assertEquals(0, report.getFailedSwitchCount());

        assertEquals(0, report.getTotalSuccessfulSwitchingOverheadNanos());
        assertEquals(0, report.getTotalFailedSwitchingOverheadNanos());

        assertTrue(report.getLatestWorkloadProfile().isEmpty());
    }

    @Test
    void requestMetricsAreAggregatedCorrectly() {

        PerformanceAnalyzer analyzer = new PerformanceAnalyzer();

        analyzer.onRequestCompleted(
                createEvent(1, CacheEvent.Operation.GET, CacheEvent.Outcome.HIT),
                100,
                0);

        analyzer.onRequestCompleted(
                createEvent(2, CacheEvent.Operation.GET, CacheEvent.Outcome.MISS),
                300,
                1);

        analyzer.onRequestCompleted(
                createEvent(3, CacheEvent.Operation.PUT, CacheEvent.Outcome.INSERT),
                200,
                1);

        PerformanceReport report = analyzer.getCurrentReport();

        assertEquals(3, report.getRequestCount());
        assertEquals(1, report.getHitCount());
        assertEquals(1, report.getMissCount());
        assertEquals(1, report.getEvictionCount());

        assertEquals(600, report.getTotalRequestProcessingNanos());
        assertEquals(100, report.getMinimumRequestProcessingNanos());
        assertEquals(300, report.getMaximumRequestProcessingNanos());

        assertEquals(200.0, report.getAverageRequestProcessingNanos(), 0.000001);
        assertEquals(0.5, report.getHitRatio(), 0.000001);
    }

    @Test
    void putRequestsDoNotAffectHitAndMissCounts() {

        PerformanceAnalyzer analyzer = new PerformanceAnalyzer();

        analyzer.onRequestCompleted(
                createEvent(1, CacheEvent.Operation.PUT, CacheEvent.Outcome.INSERT),
                100,
                0);

        analyzer.onRequestCompleted(
                createEvent(2, CacheEvent.Operation.PUT, CacheEvent.Outcome.UPDATE),
                150,
                0);

        PerformanceReport report = analyzer.getCurrentReport();

        assertEquals(2, report.getRequestCount());
        assertEquals(0, report.getHitCount());
        assertEquals(0, report.getMissCount());
        assertEquals(0.0, report.getHitRatio());
    }

    @Test
    void evictionCountCannotDecrease() {

        PerformanceAnalyzer analyzer = new PerformanceAnalyzer();

        analyzer.onRequestCompleted(
                createEvent(1, CacheEvent.Operation.GET, CacheEvent.Outcome.HIT),
                100,
                2);

        assertThrows(
                IllegalArgumentException.class,
                () -> analyzer.onRequestCompleted(
                        createEvent(2, CacheEvent.Operation.GET, CacheEvent.Outcome.MISS),
                        150,
                        1));

        PerformanceReport report = analyzer.getCurrentReport();

        assertEquals(1, report.getRequestCount());
        assertEquals(2, report.getEvictionCount());
    }

    @Test
    void successfulPolicySwitchMetricsAreAggregated() {

        PerformanceAnalyzer analyzer = new PerformanceAnalyzer();

        analyzer.onPolicySwitchCompleted(
                ReplacementPolicyType.FIFO,
                ReplacementPolicyType.LRU,
                1000);

        analyzer.onPolicySwitchCompleted(
                ReplacementPolicyType.LRU,
                ReplacementPolicyType.LFU,
                3000);

        PerformanceReport report = analyzer.getCurrentReport();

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
    void failedPolicySwitchMetricsAreAggregated() {

        PerformanceAnalyzer analyzer = new PerformanceAnalyzer();

        analyzer.onPolicySwitchFailed(
                ReplacementPolicyType.FIFO,
                ReplacementPolicyType.LRU,
                500);

        analyzer.onPolicySwitchFailed(
                ReplacementPolicyType.FIFO,
                ReplacementPolicyType.LFU,
                1500);

        PerformanceReport report = analyzer.getCurrentReport();

        assertEquals(2, report.getFailedSwitchCount());

        assertEquals(
                2000,
                report.getTotalFailedSwitchingOverheadNanos());

        assertEquals(0, report.getSuccessfulSwitchCount());
    }

    @Test
    void nullRequestEventIsRejected() {

        PerformanceAnalyzer analyzer = new PerformanceAnalyzer();

        assertThrows(
                NullPointerException.class,
                () -> analyzer.onRequestCompleted(null, 100, 0));
    }

    @Test
    void negativeRequestDurationIsRejected() {

        PerformanceAnalyzer analyzer = new PerformanceAnalyzer();

        assertThrows(
                IllegalArgumentException.class,
                () -> analyzer.onRequestCompleted(
                        createEvent(1, CacheEvent.Operation.GET, CacheEvent.Outcome.HIT),
                        -1,
                        0));
    }

    @Test
    void negativeEvictionCountIsRejected() {

        PerformanceAnalyzer analyzer = new PerformanceAnalyzer();

        assertThrows(
                IllegalArgumentException.class,
                () -> analyzer.onRequestCompleted(
                        createEvent(1, CacheEvent.Operation.GET, CacheEvent.Outcome.HIT),
                        100,
                        -1));
    }

    @Test
    void nullPolicyIsRejected() {

        PerformanceAnalyzer analyzer = new PerformanceAnalyzer();

        assertThrows(
                NullPointerException.class,
                () -> analyzer.onPolicySwitchCompleted(
                        null,
                        ReplacementPolicyType.LRU,
                        100));

        assertThrows(
                NullPointerException.class,
                () -> analyzer.onPolicySwitchFailed(
                        ReplacementPolicyType.FIFO,
                        null,
                        100));
    }

    @Test
    void negativeSwitchDurationIsRejected() {

        PerformanceAnalyzer analyzer = new PerformanceAnalyzer();

        assertThrows(
                IllegalArgumentException.class,
                () -> analyzer.onPolicySwitchCompleted(
                        ReplacementPolicyType.FIFO,
                        ReplacementPolicyType.LRU,
                        -1));

        assertThrows(
                IllegalArgumentException.class,
                () -> analyzer.onPolicySwitchFailed(
                        ReplacementPolicyType.FIFO,
                        ReplacementPolicyType.LRU,
                        -1));
    }

    @Test
    void nullWorkloadProfileIsRejected() {

        PerformanceAnalyzer analyzer = new PerformanceAnalyzer();

        assertThrows(
                NullPointerException.class,
                () -> analyzer.recordWorkloadProfile(null));
    }

    private static CacheEvent<String> createEvent(
            long sequence,
            CacheEvent.Operation operation,
            CacheEvent.Outcome outcome) {

        return new CacheEvent<>(
                sequence,
                operation,
                "key-" + sequence,
                outcome);
    }
}
