package io.github.virajgadhe.cachemorph.benchmark;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BenchmarkResultsJsonExporterTest {

    private final BenchmarkResultsJsonExporter exporter =
            new BenchmarkResultsJsonExporter();

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void exportsAllFourStrategiesAndTimingMeasurements() throws Exception {

        List<CacheOperation<String, Integer>> trace = createTrace();

        Map<PolicyBenchmarkResult.Strategy, PolicyBenchmarkResult> results =
                createRunner().benchmark(trace);

        JsonNode root = objectMapper.readTree(exporter.toJson(results, 2));

        assertEquals(1, root.get("schemaVersion").asInt());

        JsonNode metadata = root.get("metadata");

        assertEquals(2, metadata.get("cacheCapacity").asInt());
        assertEquals(trace.size(), metadata.get("traceRequestCount").asInt());
        assertEquals("EMPTY", metadata.get("initialCacheState").asText());
        assertTrue(metadata.get("identicalTraceForAllStrategies").asBoolean());
        assertEquals(3, metadata.get("warmupRounds").asInt());
        assertEquals(7, metadata.get("measurementRounds").asInt());

        JsonNode strategies = root.get("strategies");

        assertEquals(4, strategies.size());

        for (int index = 0; index < PolicyBenchmarkResult.Strategy.values().length; index++) {

            PolicyBenchmarkResult.Strategy expectedStrategy =
                    PolicyBenchmarkResult.Strategy.values()[index];

            JsonNode strategy = strategies.get(index);

            assertEquals(
                    expectedStrategy.name(),
                    strategy.get("strategy").asText());

            assertNotNull(strategy.get("finalPolicyType"));

            JsonNode requestMetrics = strategy.get("requestMetrics");

            assertEquals(
                    trace.size(),
                    requestMetrics.get("requestCount").asInt());

            assertEquals(2, requestMetrics.get("hitCount").asInt());
            assertEquals(1, requestMetrics.get("missCount").asInt());
            assertEquals(2.0 / 3.0,
                    requestMetrics.get("readHitRatio").asDouble(),
                    0.000001);

            JsonNode timing = strategy.get("timing");

            assertEquals(7, timing.get("sampleCount").asInt());
            assertEquals(7, timing.get("executionTimeSamplesNanos").size());

            assertTrue(timing.get("meanExecutionTimeNanos").asDouble() >= 0);
            assertTrue(timing.get("medianExecutionTimeNanos").asDouble() >= 0);
            assertTrue(timing.get("minimumExecutionTimeNanos").asLong() >= 0);
            assertTrue(timing.get("maximumExecutionTimeNanos").asLong() >= 0);
            assertTrue(timing.get("throughputOperationsPerSecond").asDouble() >= 0);

            assertNotNull(strategy.get("policySwitchMetrics"));
        }
    }

    @Test
    void writesBenchmarkResultsToJsonFile(@TempDir Path temporaryDirectory)
            throws Exception {

        Map<PolicyBenchmarkResult.Strategy, PolicyBenchmarkResult> results =
                createRunner().benchmark(createTrace());

        Path outputFile = temporaryDirectory.resolve("benchmark-results.json");

        exporter.writeTo(outputFile, results, 2);

        assertTrue(Files.exists(outputFile));

        JsonNode root = objectMapper.readTree(Files.readString(outputFile));

        assertEquals(1, root.get("schemaVersion").asInt());
        assertEquals(4, root.get("strategies").size());
    }

    @Test
    void rejectsMissingStrategyResults() {

        Map<PolicyBenchmarkResult.Strategy, PolicyBenchmarkResult> results =
                createRunner().benchmark(createTrace());

        assertThrows(
                IllegalArgumentException.class,
                () -> exporter.toJson(
                        Map.of(
                                PolicyBenchmarkResult.Strategy.FIFO,
                                results.get(PolicyBenchmarkResult.Strategy.FIFO)),
                        2));
    }

    @Test
    void rejectsDifferentTraceLengthsAcrossStrategies() {

        Map<PolicyBenchmarkResult.Strategy, PolicyBenchmarkResult> results =
                new EnumMap<>(createRunner().benchmark(createTrace()));

        PolicyBenchmarkResult shorterTraceResult = createRunner()
                .benchmark(List.of(CacheOperation.put("A", 1)))
                .get(PolicyBenchmarkResult.Strategy.LRU);

        results.put(PolicyBenchmarkResult.Strategy.LRU, shorterTraceResult);

        assertThrows(
                IllegalArgumentException.class,
                () -> exporter.toJson(results, 2));
    }

    @Test
    void rejectsInvalidCapacityAndNullArguments(@TempDir Path temporaryDirectory) {

        Map<PolicyBenchmarkResult.Strategy, PolicyBenchmarkResult> results =
                createRunner().benchmark(createTrace());

        assertThrows(
                IllegalArgumentException.class,
                () -> exporter.toJson(results, 0));

        assertThrows(
                NullPointerException.class,
                () -> exporter.toJson(null, 2));

        assertThrows(
                NullPointerException.class,
                () -> exporter.writeTo(null, results, 2));

        assertThrows(
                NullPointerException.class,
                () -> exporter.writeTo(
                        temporaryDirectory.resolve("result.json"),
                        null,
                        2));
    }

    private PolicyBenchmarkRunner<String, Integer> createRunner() {
        return new PolicyBenchmarkRunner<>(2, 3);
    }

    private List<CacheOperation<String, Integer>> createTrace() {
        return List.of(
                CacheOperation.put("A", 1),
                CacheOperation.put("B", 2),
                CacheOperation.get("A"),
                CacheOperation.get("missing"),
                CacheOperation.put("C", 3),
                CacheOperation.get("C"));
    }
}
