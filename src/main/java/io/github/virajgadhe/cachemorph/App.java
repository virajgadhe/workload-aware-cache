package io.github.virajgadhe.cachemorph;

import io.github.virajgadhe.cachemorph.adaptive.AdaptiveCache;
import io.github.virajgadhe.cachemorph.adaptive.AdaptiveControllerConfig;
import io.github.virajgadhe.cachemorph.benchmark.CacheOperation;
import io.github.virajgadhe.cachemorph.cache.FifoPolicy;
import io.github.virajgadhe.cachemorph.cache.ReplacementPolicyType;
import io.github.virajgadhe.cachemorph.performance.PerformanceReport;
import io.github.virajgadhe.cachemorph.performance.PerformanceReportJsonExporter;
import io.github.virajgadhe.cachemorph.product.Product;
import io.github.virajgadhe.cachemorph.product.ProductCatalog;
import io.github.virajgadhe.cachemorph.product.ProductWorkloadGenerator;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

public final class App {

    private static final int CACHE_CAPACITY = 16;
    private static final int WINDOW_CAPACITY = 20;

    private static final long WORKLOAD_SEED = 20261113L;

    private static final int UNIFORM_REQUESTS = 160;
    private static final int HOT_SET_REQUESTS = 160;
    private static final int SKEWED_REQUESTS = 160;
    private static final int SEQUENTIAL_REQUESTS = 96;
    private static final int CHANGING_REQUESTS = 180;

    private static final int HOT_SET_SIZE = 4;
    private static final double HOT_SET_PROBABILITY = 0.90;

    private App() {
    }

    public static void main(String[] args) throws IOException {

        System.out.println("========================================");
        System.out.println("               CacheMorph");
        System.out.println("          Product-Based Demo");
        System.out.println("========================================");

        ProductCatalog catalog = ProductCatalog.standard();

        if (catalog.size() <= CACHE_CAPACITY) {
            throw new IllegalStateException(
                    "Product catalogue must contain more products than cache capacity");
        }

        ProductWorkloadGenerator workloadGenerator =
                new ProductWorkloadGenerator(catalog, WORKLOAD_SEED);

        AdaptiveCache<String, Product> cache = new AdaptiveCache<>(
                CACHE_CAPACITY,
                WINDOW_CAPACITY,
                new FifoPolicy<>(),
                new AdaptiveControllerConfig(0.50, 0.50, 3));

        System.out.println("\nProducts in catalogue: " + catalog.size());
        System.out.println("Cache capacity: " + CACHE_CAPACITY);
        System.out.println("Initial policy: " + cache.getActivePolicyType());
        System.out.println("Workload seed: " + WORKLOAD_SEED);

        runPhase(
                cache,
                "Phase 1: Uniform workload",
                workloadGenerator.uniformAccess(UNIFORM_REQUESTS));

        runPhase(
                cache,
                "Phase 2: Repeated hot set workload",
                workloadGenerator.repeatedHotSet(
                        HOT_SET_REQUESTS,
                        HOT_SET_SIZE));

        runPhase(
                cache,
                "Phase 3: Highly skewed workload",
                workloadGenerator.highlySkewed(
                        SKEWED_REQUESTS,
                        HOT_SET_SIZE,
                        HOT_SET_PROBABILITY));

        runPhase(
                cache,
                "Phase 4: Sequential scan workload",
                workloadGenerator.sequentialScan(SEQUENTIAL_REQUESTS));

        runPhase(
                cache,
                "Phase 5: Changing workload",
                workloadGenerator.changingWorkload(
                        CHANGING_REQUESTS,
                        HOT_SET_SIZE,
                        HOT_SET_PROBABILITY));

        PerformanceReport report = cache.getPerformanceReport();

        printFinalReport(report, cache);

        Path outputPath = args.length > 0
                ? Path.of(args[0])
                : Path.of("reports", "performance-report.json");

        Path parent = outputPath.toAbsolutePath().getParent();

        if (parent != null) {
            Files.createDirectories(parent);
        }

        PerformanceReportJsonExporter exporter =
                new PerformanceReportJsonExporter();

        exporter.writeTo(outputPath, report);

        System.out.println("\nJSON report exported to: " + outputPath);
        System.out.println("\nCacheMorph execution completed.");
    }

    private static void runPhase(
            AdaptiveCache<String, Product> cache,
            String phaseName,
            List<CacheOperation<String, Product>> operations) {

        long hits = 0;
        long misses = 0;
        long puts = 0;

        PerformanceReport reportBefore = cache.getPerformanceReport();

        System.out.println("\n----------------------------------------");
        System.out.println(phaseName);
        System.out.println("----------------------------------------");

        for (CacheOperation<String, Product> operation : operations) {

            ReplacementPolicyType previousPolicy =
                    cache.getActivePolicyType();

            if (operation.type() == CacheOperation.Type.GET) {

                Optional<Product> result = cache.get(operation.key());

                if (result.isPresent()) {
                    hits++;
                } else {
                    misses++;
                }

            } else {

                cache.put(operation.key(), operation.value());
                puts++;
            }

            printPolicyChange(
                    previousPolicy,
                    cache.getActivePolicyType());
        }

        PerformanceReport phaseReport = cache.getPerformanceReport();

        System.out.println("Requests: " + operations.size());
        System.out.println("PUT operations: " + puts);
        System.out.println("GET hits: " + hits);
        System.out.println("GET misses: " + misses);
        System.out.println(
                "Evictions this phase: "
                        + (phaseReport.getEvictionCount()
                        - reportBefore.getEvictionCount()));

        System.out.println(
                "Successful switches this phase: "
                        + (phaseReport.getSuccessfulSwitchCount()
                        - reportBefore.getSuccessfulSwitchCount()));

        System.out.println(
                "Cache occupancy: " + cache.size() + "/" + cache.capacity());

        System.out.println("Active policy: " + cache.getActivePolicyType());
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
            AdaptiveCache<String, Product> cache) {

        System.out.println("\n========================================");
        System.out.println("             Final Results");
        System.out.println("========================================");

        System.out.println("Total requests: " + report.getRequestCount());
        System.out.println("GET hits: " + report.getHitCount());
        System.out.println("GET misses: " + report.getMissCount());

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
