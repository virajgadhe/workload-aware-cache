package io.github.virajgadhe.cachemorph;

import io.github.virajgadhe.cachemorph.adaptive.AdaptiveCache;
import io.github.virajgadhe.cachemorph.adaptive.AdaptiveControllerConfig;
import io.github.virajgadhe.cachemorph.cache.FifoPolicy;
import io.github.virajgadhe.cachemorph.cache.ReplacementPolicyType;
import io.github.virajgadhe.cachemorph.performance.PerformanceReport;
import io.github.virajgadhe.cachemorph.performance.PerformanceReportJsonExporter;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

public final class App {

    private static final int CACHE_CAPACITY = 16;
    private static final int WINDOW_CAPACITY = 20;

    private App() {
    }

    public static void main(String[] args) throws IOException {

        System.out.println("========================================");
        System.out.println("               CacheMorph");
        System.out.println("========================================");

        AdaptiveCache<String, Integer> cache = new AdaptiveCache<>(
                CACHE_CAPACITY,
                WINDOW_CAPACITY,
                new FifoPolicy<>(),
                new AdaptiveControllerConfig(0.50, 0.50, 3));

        System.out.println("\nInitial policy: FIFO");

        runUniformWorkload(cache);
        runRepeatedKeyWorkload(cache);
        runSingleKeyWorkload(cache);
        runNewKeysWorkload(cache);
        runMissingKeyWorkload(cache);

        PerformanceReport report = cache.getPerformanceReport();

        printFinalReport(report, cache);

        Path outputPath = args.length > 0
                ? Path.of(args[0])
                : Path.of("reports", "performance-report.json");

        Path parent = outputPath.toAbsolutePath().getParent();

        if (parent != null) {
            Files.createDirectories(parent);
        }

        PerformanceReportJsonExporter exporter = new PerformanceReportJsonExporter();

        exporter.writeTo(outputPath, report);

        System.out.println("\nJSON report exported to: " + outputPath);
        System.out.println("\nCacheMorph execution completed.");
    }

    private static void runUniformWorkload(
            AdaptiveCache<String, Integer> cache) {

        System.out.println("\nPhase 1: Uniform workload");

        for (int i = 0; i < 20; i++) {
            executePut(cache, "U" + i, i);
        }
    }

    private static void runRepeatedKeyWorkload(
            AdaptiveCache<String, Integer> cache) {

        System.out.println("\nPhase 2: Repeated access to two keys");

        for (int i = 0; i < 40; i++) {
            executeGet(cache, i % 2 == 0 ? "U18" : "U19");
        }
    }

    private static void runSingleKeyWorkload(
            AdaptiveCache<String, Integer> cache) {

        System.out.println("\nPhase 3: Repeated access to one key");

        for (int i = 0; i < 30; i++) {
            executeGet(cache, "U19");
        }
    }

    private static void runNewKeysWorkload(
            AdaptiveCache<String, Integer> cache) {

        System.out.println("\nPhase 4: New distinct keys");

        for (int i = 0; i < 40; i++) {
            executePut(cache, "N" + i, i);
        }
    }

    private static void runMissingKeyWorkload(
            AdaptiveCache<String, Integer> cache) {

        System.out.println("\nPhase 5: Uncached key requests");

        for (int i = 0; i < 20; i++) {
            executeGet(cache, "M" + i);
        }
    }

    private static void executeGet(
            AdaptiveCache<String, Integer> cache,
            String key) {

        ReplacementPolicyType previousPolicy = cache.getActivePolicyType();

        cache.get(key);

        printPolicyChange(previousPolicy, cache.getActivePolicyType());
    }

    private static void executePut(
            AdaptiveCache<String, Integer> cache,
            String key,
            Integer value) {

        ReplacementPolicyType previousPolicy = cache.getActivePolicyType();

        cache.put(key, value);

        printPolicyChange(previousPolicy, cache.getActivePolicyType());
    }

    private static void printPolicyChange(
            ReplacementPolicyType previousPolicy,
            ReplacementPolicyType currentPolicy) {

        if (previousPolicy != currentPolicy) {
            System.out.println(
                    "ADAPTATION: "
                            + previousPolicy
                            + " -> "
                            + currentPolicy);
        }
    }

    private static void printFinalReport(
            PerformanceReport report,
            AdaptiveCache<String, Integer> cache) {

        System.out.println("\n========================================");
        System.out.println("             Final Results");
        System.out.println("========================================");

        System.out.println("Total requests: " + report.getRequestCount());

        System.out.printf(
                "Read hit ratio: %.2f%%%n",
                report.getHitRatio() * 100);

        System.out.println("Evictions: " + report.getEvictionCount());

        System.out.println(
                "Successful policy switches: "
                        + report.getSuccessfulSwitchCount());

        System.out.println(
                "Failed policy switches: "
                        + report.getFailedSwitchCount());

        System.out.println(
                "Active policy: " + cache.getActivePolicyType());

        System.out.println(
                "Average request time: "
                        + report.getAverageRequestProcessingNanos()
                        + " ns");

        System.out.println(
                "Average switching overhead: "
                        + report.getAverageSuccessfulSwitchingOverheadNanos()
                        + " ns");
    }
}
