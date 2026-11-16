package io.github.virajgadhe.cachemorph;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AppTest {

    @TempDir
    Path tempDir;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void applicationStartupCompletesAndExportsValidJsonReport()
            throws IOException {

        PrintStream originalOut = System.out;
        ByteArrayOutputStream output = new ByteArrayOutputStream();

        Path reportPath = tempDir.resolve("performance-report.json");

        try (PrintStream capture = new PrintStream(
                output, true, StandardCharsets.UTF_8)) {

            System.setOut(capture);

            App.main(new String[] { reportPath.toString() });

        } finally {
            System.setOut(originalOut);
        }

        String consoleOutput = output.toString(StandardCharsets.UTF_8);

        assertTrue(
                consoleOutput.contains("CacheMorph"),
                "Application should display its name during startup");

        assertTrue(
                consoleOutput.contains("CacheMorph execution completed."),
                "Application should complete its execution");

        assertTrue(consoleOutput.contains("Products in catalogue: 32"));
        assertTrue(consoleOutput.contains("Cache capacity: 16"));

        for (String phase : List.of(
                "Phase 1: Uniform workload",
                "Phase 2: Repeated hot set workload",
                "Phase 3: Highly skewed workload",
                "Phase 4: Sequential scan workload",
                "Phase 5: Changing workload")) {

            assertTrue(
                    consoleOutput.contains(phase),
                    "Application should execute " + phase);
        }

        assertTrue(consoleOutput.contains("Total requests: 756"));

        assertTrue(
                Files.exists(reportPath),
                "Application should export a performance report");

        JsonNode report = objectMapper.readTree(
                Files.readString(reportPath, StandardCharsets.UTF_8));

        assertTrue(
                report.isObject(),
                "Exported report should be a JSON object");

        for (String section : List.of(
                "schemaVersion",
                "requestMetrics",
                "policySwitchMetrics",
                "latestWorkloadProfile")) {

            assertTrue(
                    report.has(section),
                    "Exported report should contain " + section);
        }

        JsonNode schemaVersion = report.get("schemaVersion");

        assertTrue(
                schemaVersion.isInt(),
                "schemaVersion should be an integer");

        assertEquals(
                1,
                schemaVersion.intValue(),
                "Exported report should use schema version 1");

        Path historyPath = tempDir.resolve("demo-history.json");

        assertTrue(
                Files.exists(historyPath),
                "Application should export demo history separately");

        JsonNode history = objectMapper.readTree(
                Files.readString(historyPath, StandardCharsets.UTF_8));

        for (String section : List.of(
                "schemaVersion",
                "cacheCapacity",
                "cacheOccupancy",
                "activePolicy",
                "cacheSnapshot",
                "evictionHistory",
                "workloadProfileHistory",
                "adaptiveDecisionHistory")) {

            assertTrue(
                    history.has(section),
                    "Demo history should contain " + section);
        }

        assertEquals(1, history.get("schemaVersion").asInt());
        assertTrue(history.get("cacheSnapshot").isArray());
        assertTrue(history.get("evictionHistory").isArray());
        assertTrue(history.get("workloadProfileHistory").size() > 0);
        assertTrue(history.get("adaptiveDecisionHistory").size() > 0);
    }

    @Test
    void benchmarkModeRunsAllFourStrategiesOnTheSameTrace() throws IOException {

        PrintStream originalOut = System.out;
        ByteArrayOutputStream output = new ByteArrayOutputStream();

        Path benchmarkPath = tempDir.resolve("benchmark-results.json");

        try (PrintStream capture = new PrintStream(
                output, true, StandardCharsets.UTF_8)) {

            System.setOut(capture);

            App.main(new String[] {
                    "benchmark",
                    benchmarkPath.toString()
            });

        } finally {
            System.setOut(originalOut);
        }

        String consoleOutput = output.toString(StandardCharsets.UTF_8);

        assertTrue(consoleOutput.contains("Benchmark Mode"));
        assertTrue(consoleOutput.contains("Trace requests: 756"));
        assertTrue(consoleOutput.contains("Initial cache state: empty"));

        for (String strategy : List.of("FIFO", "LRU", "LFU", "ADAPTIVE")) {
            assertTrue(
                    consoleOutput.contains(strategy),
                    "Benchmark output should include " + strategy);
        }

        long completedStrategyRows = consoleOutput.lines()
                .filter(line -> line.contains("requests=756"))
                .count();

        assertEquals(
                4,
                completedStrategyRows,
                "All four strategies should process the complete trace");

        assertTrue(
                consoleOutput.contains("All four strategies replayed the same immutable trace."));

        assertTrue(
                consoleOutput.contains("Benchmark results exported to:"));

        assertTrue(Files.exists(benchmarkPath));

        JsonNode benchmark = objectMapper.readTree(
                Files.readString(benchmarkPath, StandardCharsets.UTF_8));

        assertEquals(1, benchmark.get("schemaVersion").asInt());
        assertEquals(16, benchmark.get("metadata").get("cacheCapacity").asInt());
        assertEquals(756, benchmark.get("metadata").get("traceRequestCount").asInt());
        assertEquals(4, benchmark.get("strategies").size());

        for (JsonNode strategy : benchmark.get("strategies")) {
            assertEquals(7, strategy.get("timing").get("sampleCount").asInt());
            assertEquals(756, strategy.get("requestMetrics").get("requestCount").asInt());
        }
    }

    @Test
    void workloadBenchmarkModeExportsAllFiveWorkloadReports()
            throws IOException {

        PrintStream originalOut = System.out;
        ByteArrayOutputStream output = new ByteArrayOutputStream();

        Path outputDirectory = tempDir.resolve("workload-benchmarks");

        try (PrintStream capture = new PrintStream(
                output, true, StandardCharsets.UTF_8)) {

            System.setOut(capture);

            App.main(new String[] {
                    "benchmark-workloads",
                    outputDirectory.toString()
            });

        } finally {
            System.setOut(originalOut);
        }

        String consoleOutput = output.toString(StandardCharsets.UTF_8);

        assertTrue(consoleOutput.contains("Per-Workload Benchmark Mode"));
        assertTrue(consoleOutput.contains("All workload benchmarks completed."));

        List<String> workloadIds = List.of(
                "uniform",
                "hot-set",
                "highly-skewed",
                "sequential-scan",
                "changing"
        );

        List<Integer> requestCounts = List.of(160, 160, 160, 96, 180);

        List<String> expectedStrategies = List.of(
                "FIFO", "LRU", "LFU", "ADAPTIVE"
        );

        for (int index = 0; index < workloadIds.size(); index++) {
            String workload = workloadIds.get(index);
            int expectedRequests = requestCounts.get(index);

            Path reportPath = outputDirectory.resolve(workload + ".json");

            assertTrue(
                    Files.exists(reportPath),
                    "Missing benchmark report for " + workload
            );

            JsonNode benchmark = objectMapper.readTree(
                    Files.readString(reportPath, StandardCharsets.UTF_8)
            );

            assertEquals(1, benchmark.get("schemaVersion").asInt());

            JsonNode metadata = benchmark.get("metadata");

            assertEquals(16, metadata.get("cacheCapacity").asInt());
            assertEquals(
                    expectedRequests,
                    metadata.get("traceRequestCount").asInt()
            );
            assertEquals("EMPTY", metadata.get("initialCacheState").asText());
            assertTrue(
                    metadata.get("identicalTraceForAllStrategies").asBoolean()
            );
            assertEquals(3, metadata.get("warmupRounds").asInt());
            assertEquals(7, metadata.get("measurementRounds").asInt());

            JsonNode strategies = benchmark.get("strategies");

            assertEquals(4, strategies.size());

            for (int strategyIndex = 0;
                    strategyIndex < expectedStrategies.size();
                    strategyIndex++) {

                JsonNode strategy = strategies.get(strategyIndex);

                assertEquals(
                        expectedStrategies.get(strategyIndex),
                        strategy.get("strategy").asText()
                );

                assertEquals(
                        expectedRequests,
                        strategy.get("requestMetrics")
                                .get("requestCount").asInt()
                );

                assertEquals(
                        7,
                        strategy.get("timing").get("sampleCount").asInt()
                );
            }
        }
    }

}
