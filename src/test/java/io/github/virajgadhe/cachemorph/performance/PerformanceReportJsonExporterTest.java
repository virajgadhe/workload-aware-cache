package io.github.virajgadhe.cachemorph.performance;

import io.github.virajgadhe.cachemorph.workload.WorkloadProfile;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class PerformanceReportJsonExporterTest {

    private final PerformanceReportJsonExporter exporter =
            new PerformanceReportJsonExporter();

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void exportsRequestMetricsCorrectly() throws Exception {

        PerformanceReport report = createReport(
                Optional.empty());

        JsonNode root = objectMapper.readTree(exporter.toJson(report));

        JsonNode requestMetrics = root.get("requestMetrics");

        assertEquals(1, root.get("schemaVersion").asInt());

        assertEquals(10, requestMetrics.get("requestCount").asLong());
        assertEquals(6, requestMetrics.get("hitCount").asLong());
        assertEquals(2, requestMetrics.get("missCount").asLong());
        assertEquals(0.75, requestMetrics.get("readHitRatio").asDouble());
        assertEquals(3, requestMetrics.get("evictionCount").asLong());

        JsonNode processingTime = requestMetrics.get("processingTimeNanos");

        assertEquals(1000, processingTime.get("total").asLong());
        assertEquals(100.0, processingTime.get("average").asDouble());
        assertEquals(50, processingTime.get("minimum").asLong());
        assertEquals(200, processingTime.get("maximum").asLong());
    }

    @Test
    void exportsPolicySwitchMetricsCorrectly() throws Exception {

        PerformanceReport report = createReport(
                Optional.empty());

        JsonNode root = objectMapper.readTree(exporter.toJson(report));

        JsonNode switchMetrics = root.get("policySwitchMetrics");

        assertEquals(
                2,
                switchMetrics.get("successfulSwitchCount").asLong());

        assertEquals(
                1,
                switchMetrics.get("failedSwitchCount").asLong());

        JsonNode successfulOverhead =
                switchMetrics.get("successfulSwitchingOverheadNanos");

        assertEquals(500, successfulOverhead.get("total").asLong());
        assertEquals(250.0, successfulOverhead.get("average").asDouble());

        JsonNode failedOverhead =
                switchMetrics.get("failedSwitchingOverheadNanos");

        assertEquals(120, failedOverhead.get("total").asLong());
        assertEquals(120.0, failedOverhead.get("average").asDouble());
    }

    @Test
    void exportsWorkloadProfileWithoutIndividualKeys() throws Exception {

        WorkloadProfile<String> profile = createWorkloadProfile();

        PerformanceReport report = createReport(Optional.of(profile));

        String json = exporter.toJson(report);

        JsonNode root = objectMapper.readTree(json);
        JsonNode workloadProfile = root.get("latestWorkloadProfile");

        assertEquals(4, workloadProfile.get("requestCount").asLong());
        assertEquals(3, workloadProfile.get("readCount").asLong());
        assertEquals(1, workloadProfile.get("writeCount").asLong());
        assertEquals(2, workloadProfile.get("hitCount").asLong());
        assertEquals(1, workloadProfile.get("missCount").asLong());
        assertEquals(1, workloadProfile.get("insertCount").asLong());
        assertEquals(0, workloadProfile.get("updateCount").asLong());
        assertEquals(3, workloadProfile.get("uniqueKeyCount").asInt());
        assertEquals(0.25, workloadProfile.get("reuseRate").asDouble());

        assertFalse(json.contains("keyFrequencies"));
        assertFalse(json.contains("alpha"));
    }

    @Test
    void exportsNullWhenWorkloadProfileIsUnavailable() throws Exception {

        PerformanceReport report = createReport(Optional.empty());

        JsonNode root = objectMapper.readTree(exporter.toJson(report));

        assertTrue(root.get("latestWorkloadProfile").isNull());
    }

    @Test
    void exportsEmptyReportCorrectly() throws Exception {

        PerformanceReport report = new PerformanceReport(
                0,
                0,
                0,
                0,
                0,
                0,
                0,
                0,
                0,
                0,
                0,
                Optional.empty());

        JsonNode root = objectMapper.readTree(exporter.toJson(report));

        JsonNode requestMetrics = root.get("requestMetrics");
        JsonNode switchMetrics = root.get("policySwitchMetrics");

        assertEquals(0, requestMetrics.get("requestCount").asLong());
        assertEquals(0.0, requestMetrics.get("readHitRatio").asDouble());

        assertEquals(
                0,
                switchMetrics.get("successfulSwitchCount").asLong());

        assertEquals(
                0,
                switchMetrics.get("failedSwitchCount").asLong());

        assertTrue(root.get("latestWorkloadProfile").isNull());
    }

    @Test
    void writesJsonToFile(@TempDir Path tempDirectory) throws Exception {

        PerformanceReport report = createReport(Optional.empty());

        Path outputFile = tempDirectory.resolve("performance-report.json");

        exporter.writeTo(outputFile, report);

        assertTrue(Files.exists(outputFile));

        String json = Files.readString(
                outputFile,
                StandardCharsets.UTF_8);

        JsonNode root = objectMapper.readTree(json);

        assertEquals(1, root.get("schemaVersion").asInt());
        assertEquals(
                10,
                root.get("requestMetrics").get("requestCount").asLong());
    }

    @Test
    void rejectsNullReport() {

        assertThrows(
                NullPointerException.class,
                () -> exporter.toJson(null));
    }

    @Test
    void rejectsNullPath() {

        assertThrows(
                NullPointerException.class,
                () -> exporter.writeTo(null, createReport(Optional.empty())));
    }

    @Test
    void rejectsNullReportWhenWritingFile(@TempDir Path tempDirectory) {

        Path outputFile = tempDirectory.resolve("performance-report.json");

        assertThrows(
                NullPointerException.class,
                () -> exporter.writeTo(outputFile, null));
    }

    private PerformanceReport createReport(
            Optional<? extends WorkloadProfile<?>> profile) {

        return new PerformanceReport(
                10,
                6,
                2,
                3,
                1000,
                50,
                200,
                2,
                1,
                500,
                120,
                profile);
    }

    private WorkloadProfile<String> createWorkloadProfile() {

        return new WorkloadProfile<>(
                4,
                3,
                1,
                2,
                1,
                1,
                0,
                Map.of(
                        "alpha", 2L,
                        "beta", 1L,
                        "gamma", 1L));
    }
}
