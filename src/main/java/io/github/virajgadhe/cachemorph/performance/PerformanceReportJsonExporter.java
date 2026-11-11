package io.github.virajgadhe.cachemorph.performance;

import io.github.virajgadhe.cachemorph.workload.WorkloadProfile;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;

/**
 * Exports performance reports as JSON.
 *
 * JSON schema version 1 separates request metrics, policy switching
 * metrics, and the latest workload profile.
 */
public final class PerformanceReportJsonExporter {

    private static final int SCHEMA_VERSION = 1;

    private final ObjectMapper objectMapper;

    public PerformanceReportJsonExporter() {
        this.objectMapper = new ObjectMapper();
    }

    /**
     * Converts a performance report into a JSON string.
     *
     * @param report performance report to export
     * @return JSON representation of the report
     */
    public String toJson(PerformanceReport report) {

        Objects.requireNonNull(
                report,
                "Performance report cannot be null");

        ExportDocument document = createDocument(report);

        return objectMapper.writeValueAsString(document);
    }

    /**
     * Writes a performance report to a UTF-8 encoded JSON file.
     * An existing file at the target path will be replaced.
     *
     * @param path destination file path
     * @param report performance report to export
     * @throws IOException if writing the file fails
     */
    public void writeTo(Path path, PerformanceReport report) throws IOException {

        Objects.requireNonNull(
                path,
                "Output path cannot be null");

        String json = toJson(report);

        Files.writeString(
                path,
                json,
                StandardCharsets.UTF_8);
    }

    private ExportDocument createDocument(PerformanceReport report) {

        RequestMetrics requestMetrics = new RequestMetrics(
                report.getRequestCount(),
                report.getHitCount(),
                report.getMissCount(),
                report.getHitRatio(),
                report.getEvictionCount(),
                new ProcessingTimeMetrics(
                        report.getTotalRequestProcessingNanos(),
                        report.getAverageRequestProcessingNanos(),
                        report.getMinimumRequestProcessingNanos(),
                        report.getMaximumRequestProcessingNanos()));

        PolicySwitchMetrics policySwitchMetrics = new PolicySwitchMetrics(
                report.getSuccessfulSwitchCount(),
                report.getFailedSwitchCount(),
                new SwitchingOverheadMetrics(
                        report.getTotalSuccessfulSwitchingOverheadNanos(),
                        report.getAverageSuccessfulSwitchingOverheadNanos()),
                new SwitchingOverheadMetrics(
                        report.getTotalFailedSwitchingOverheadNanos(),
                        calculateAverage(
                                report.getTotalFailedSwitchingOverheadNanos(),
                                report.getFailedSwitchCount())));

        WorkloadProfileMetrics workloadProfile = report
                .getLatestWorkloadProfile()
                .map(this::createWorkloadProfileMetrics)
                .orElse(null);

        return new ExportDocument(
                SCHEMA_VERSION,
                requestMetrics,
                policySwitchMetrics,
                workloadProfile);
    }

    private WorkloadProfileMetrics createWorkloadProfileMetrics(
            WorkloadProfile<?> profile) {

        return new WorkloadProfileMetrics(
                profile.getRequestCount(),
                profile.getReadCount(),
                profile.getWriteCount(),
                profile.getHitCount(),
                profile.getMissCount(),
                profile.getInsertCount(),
                profile.getUpdateCount(),
                profile.getUniqueKeyCount(),
                profile.getReuseRate());
    }

    private double calculateAverage(long total, long count) {

        if (count == 0) {
            return 0.0;
        }

        return (double) total / count;
    }

    private record ExportDocument(
            int schemaVersion,
            RequestMetrics requestMetrics,
            PolicySwitchMetrics policySwitchMetrics,
            WorkloadProfileMetrics latestWorkloadProfile) {
    }

    private record RequestMetrics(
            long requestCount,
            long hitCount,
            long missCount,
            double readHitRatio,
            long evictionCount,
            ProcessingTimeMetrics processingTimeNanos) {
    }

    private record ProcessingTimeMetrics(
            long total,
            double average,
            long minimum,
            long maximum) {
    }

    private record PolicySwitchMetrics(
            long successfulSwitchCount,
            long failedSwitchCount,
            SwitchingOverheadMetrics successfulSwitchingOverheadNanos,
            SwitchingOverheadMetrics failedSwitchingOverheadNanos) {
    }

    private record SwitchingOverheadMetrics(
            long total,
            double average) {
    }

    private record WorkloadProfileMetrics(
            long requestCount,
            long readCount,
            long writeCount,
            long hitCount,
            long missCount,
            long insertCount,
            long updateCount,
            int uniqueKeyCount,
            double reuseRate) {
    }
}
