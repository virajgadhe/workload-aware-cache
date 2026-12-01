package io.github.virajgadhe.cachemorph;

import io.github.virajgadhe.cachemorph.adaptive.AdaptiveCache;
import io.github.virajgadhe.cachemorph.adaptive.AdaptiveControllerConfig;
import io.github.virajgadhe.cachemorph.benchmark.BenchmarkResultsJsonExporter;
import io.github.virajgadhe.cachemorph.benchmark.CacheOperation;
import io.github.virajgadhe.cachemorph.benchmark.ExperimentalEvaluation;
import io.github.virajgadhe.cachemorph.benchmark.PolicyBenchmarkResult;
import io.github.virajgadhe.cachemorph.benchmark.PolicyBenchmarkRunner;
import io.github.virajgadhe.cachemorph.cache.FifoPolicy;
import io.github.virajgadhe.cachemorph.cache.ReplacementPolicyType;
import io.github.virajgadhe.cachemorph.performance.PerformanceReport;
import io.github.virajgadhe.cachemorph.performance.DemoHistoryJsonExporter;
import io.github.virajgadhe.cachemorph.performance.PerformanceReportJsonExporter;
import io.github.virajgadhe.cachemorph.product.Product;
import io.github.virajgadhe.cachemorph.product.ProductCatalog;
import io.github.virajgadhe.cachemorph.product.ProductWorkloadGenerator;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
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
    private static final double SKEWED_HOT_SET_PROBABILITY = 0.80;

    private App() {
    }

    public static void main(String[] args) throws IOException {

        if (isExperimentalEvaluationMode(args)) {
            Path outputPath = args.length > 1
                    ? Path.of(args[1])
                    : Path.of(
                            "reports",
                            "experimental-evaluation.json");
            runExperimentalEvaluationMode(outputPath);
            return;
        }

        if (isWorkloadBenchmarkMode(args)) {
            Path outputDirectory = args.length > 1
                    ? Path.of(args[1])
                    : Path.of("reports", "workload-benchmarks");
            runWorkloadBenchmarkMode(outputDirectory);
            return;
        }

        if (isBenchmarkMode(args)) {
            runBenchmarkMode(resolveBenchmarkOutputPath(args));
            return;
        }

        Path outputPath = resolveDemoReportPath(args);
        runDemoMode(outputPath);
    }

    private static boolean isBenchmarkMode(String[] args) {
        return args.length > 0
                && ("benchmark".equalsIgnoreCase(args[0])
                || "--benchmark".equalsIgnoreCase(args[0]));
    }

    private static boolean isExperimentalEvaluationMode(String[] args) {
        return args.length > 0
                && ("evaluate".equalsIgnoreCase(args[0])
                || "--evaluate".equalsIgnoreCase(args[0]));
    }

    private static boolean isWorkloadBenchmarkMode(String[] args) {
        return args.length > 0
                && ("benchmark-workloads".equalsIgnoreCase(args[0])
                || "--benchmark-workloads".equalsIgnoreCase(args[0]));
    }

    private static Path resolveBenchmarkOutputPath(String[] args) {

        Path defaultPath = Path.of("reports", "benchmark-results.json");

        if (args.length > 1) {
            return Path.of(args[1]);
        }

        return defaultPath;
    }

    private static Path resolveDemoReportPath(String[] args) {

        Path defaultPath = Path.of("reports", "performance-report.json");

        if (args.length == 0) {
            return defaultPath;
        }

        if ("demo".equalsIgnoreCase(args[0])
                || "--demo".equalsIgnoreCase(args[0])) {

            return args.length > 1 ? Path.of(args[1]) : defaultPath;
        }

        // Preserve the existing App.main(reportPath) invocation.
        return Path.of(args[0]);
    }

    private static void runDemoMode(Path outputPath) throws IOException {

        printBanner("Product-Based Demo");

        ProductCatalog catalog = ProductCatalog.standard();
        validateCatalogue(catalog);

        List<WorkloadPhase> phases = createContinuousWorkloadPhases(catalog);

        AdaptiveCache<String, Product> cache = new AdaptiveCache<>(
                CACHE_CAPACITY,
                WINDOW_CAPACITY,
                new FifoPolicy<>(),
                new AdaptiveControllerConfig(0.50, 0.50, 3),
                true);

        System.out.println("\nProducts in catalogue: " + catalog.size());
        System.out.println("Cache capacity: " + CACHE_CAPACITY);
        System.out.println("Initial policy: " + cache.getActivePolicyType());
        System.out.println("Workload seed: " + WORKLOAD_SEED);

        for (WorkloadPhase phase : phases) {
            runPhase(cache, phase);
        }

        PerformanceReport report = cache.getPerformanceReport();
        printFinalReport(report, cache);

        Path parent = outputPath.toAbsolutePath().getParent();

        if (parent != null) {
            Files.createDirectories(parent);
        }

        PerformanceReportJsonExporter exporter =
                new PerformanceReportJsonExporter();

        exporter.writeTo(outputPath, report);

        Path historyOutputPath = outputPath.resolveSibling("demo-history.json");

        DemoHistoryJsonExporter historyExporter =
                new DemoHistoryJsonExporter();

        historyExporter.writeTo(historyOutputPath, cache);

        System.out.println("\nJSON report exported to: " + outputPath);
        System.out.println("Demo history exported to: " + historyOutputPath);
        System.out.println("\nCacheMorph execution completed.");
    }

    private static void runExperimentalEvaluationMode(
            Path outputPath) throws IOException {

        printBanner("Experimental Evaluation Mode");

        ExperimentalEvaluation.Config config =
                ExperimentalEvaluation.Config.defaults();

        ExperimentalEvaluation evaluation = new ExperimentalEvaluation();

        ExperimentalEvaluation.Report report = evaluation.evaluate(config);

        evaluation.writeTo(outputPath, report);

        System.out.println("Requests per workload: "
                + config.requestsPerWorkload());
        System.out.println("Cache capacities: "
                + config.cacheCapacities());
        System.out.println("Calibration seeds: "
                + config.calibrationSeeds().size());
        System.out.println("Held-out seeds: "
                + config.heldOutSeeds().size());
        System.out.println("Warm-up rounds: "
                + config.warmupRounds());
        System.out.println("Measurement rounds: "
                + config.measurementRounds());

        System.out.printf(
                "Held-out adaptive gap vs frozen best fixed: %.2f%% "
                        + "(95%% CI +/- %.2f%%)%n",
                report.conclusion().meanGap() * 100,
                report.conclusion().meanGapCi95() * 100);

        System.out.println("Held-out aggregates within "
                + Math.round(report.conclusion().targetGap() * 100)
                + "pp target: "
                + report.conclusion().aggregatesWithinTarget()
                + "/"
                + report.conclusion().totalAggregates());
        System.out.println("Held-out average within target: "
                + report.conclusion().averageWithinTarget());

        System.out.println("Verdict: " + report.conclusion().verdict());
        System.out.println("Evaluation exported to: " + outputPath);
    }

    private static void runWorkloadBenchmarkMode(
            Path outputDirectory) throws IOException {

        printBanner("Per-Workload Benchmark Mode");

        ProductCatalog catalog = ProductCatalog.standard();
        validateCatalogue(catalog);

        List<WorkloadPhase> phases = createIndependentWorkloadPhases(catalog);

        PolicyBenchmarkRunner<String, Product> runner =
                new PolicyBenchmarkRunner<>(
                        CACHE_CAPACITY,
                        WINDOW_CAPACITY);

        BenchmarkResultsJsonExporter exporter =
                new BenchmarkResultsJsonExporter();

        Files.createDirectories(outputDirectory);

        System.out.println("Products in catalogue: " + catalog.size());
        System.out.println("Cache capacity: " + CACHE_CAPACITY);
        System.out.println("Initial cache state: empty");
        System.out.println("Workload seed: " + WORKLOAD_SEED);

        for (WorkloadPhase phase : phases) {
            Map<PolicyBenchmarkResult.Strategy, PolicyBenchmarkResult> results =
                    runner.benchmark(phase.operations());

            Path outputPath = outputDirectory.resolve(
                    phase.id() + ".json");

            exporter.writeTo(outputPath, results, CACHE_CAPACITY);

            System.out.println("\n" + phase.name());
            System.out.println("Requests: " + phase.operations().size());

            for (PolicyBenchmarkResult.Strategy strategy
                    : PolicyBenchmarkResult.Strategy.values()) {

                PolicyBenchmarkResult result = results.get(strategy);
                PerformanceReport report = result.getPerformanceReport();

                System.out.printf(
                        "%-8s | hits=%d | misses=%d | hit ratio=%.2f%%"
                                + " | evictions=%d | median=%s%n",
                        strategy,
                        report.getHitCount(),
                        report.getMissCount(),
                        report.getHitRatio() * 100,
                        report.getEvictionCount(),
                        result.getMedianExecutionTimeNanos());
            }

            System.out.println("Exported: " + outputPath);
        }

        System.out.println(
                "\nAll workload benchmarks completed. "
                        + "Each strategy used a fresh cache and the same "
                        + "trace within each workload.");
    }

    private static void runBenchmarkMode(Path outputPath) throws IOException {

        printBanner("Benchmark Mode");

        ProductCatalog catalog = ProductCatalog.standard();
        validateCatalogue(catalog);

        List<WorkloadPhase> phases = createContinuousWorkloadPhases(catalog);

        List<CacheOperation<String, Product>> trace = phases.stream()
                .flatMap(phase -> phase.operations().stream())
                .toList();

        PolicyBenchmarkRunner<String, Product> runner =
                new PolicyBenchmarkRunner<>(
                        CACHE_CAPACITY,
                        WINDOW_CAPACITY);

        Map<PolicyBenchmarkResult.Strategy, PolicyBenchmarkResult> results =
                runner.benchmark(trace);

        Path parent = outputPath.toAbsolutePath().getParent();

        if (parent != null) {
            Files.createDirectories(parent);
        }

        BenchmarkResultsJsonExporter exporter =
                new BenchmarkResultsJsonExporter();

        exporter.writeTo(outputPath, results, CACHE_CAPACITY);

        System.out.println("\nProducts in catalogue: " + catalog.size());
        System.out.println("Cache capacity: " + CACHE_CAPACITY);
        System.out.println("Initial cache state: empty");
        System.out.println("Workload seed: " + WORKLOAD_SEED);
        System.out.println("Trace requests: " + trace.size());

        System.out.println("\nStrategy results");
        System.out.println("--------------------------------------------------------------------------");

        for (PolicyBenchmarkResult.Strategy strategy : List.of(
                PolicyBenchmarkResult.Strategy.FIFO,
                PolicyBenchmarkResult.Strategy.LRU,
                PolicyBenchmarkResult.Strategy.LFU,
                PolicyBenchmarkResult.Strategy.ADAPTIVE)) {

            PolicyBenchmarkResult result = results.get(strategy);
            PerformanceReport report = result.getPerformanceReport();

            System.out.printf(
                    "%-8s | final=%-4s | requests=%d | hits=%d | misses=%d"
                            + " | hit ratio=%.2f%% | evictions=%d | switches=%d%n",
                    strategy,
                    result.getFinalPolicyType(),
                    report.getRequestCount(),
                    report.getHitCount(),
                    report.getMissCount(),
                    report.getHitRatio() * 100,
                    report.getEvictionCount(),
                    report.getSuccessfulSwitchCount());
        }

        System.out.println("--------------------------------------------------------------------------");
        System.out.println("\nAll four strategies replayed the same immutable trace.");
        System.out.println("Benchmark results exported to: " + outputPath);
        System.out.println("Benchmark execution completed.");
    }

    private static List<WorkloadPhase> createIndependentWorkloadPhases(
            ProductCatalog catalog) {

        ProductWorkloadGenerator generator =
                new ProductWorkloadGenerator(catalog, WORKLOAD_SEED);

        return List.of(
                new WorkloadPhase(
                        "uniform",
                        "Phase 1: Uniform workload",
                        generator.uniformAccess(UNIFORM_REQUESTS)),

                new WorkloadPhase(
                        "hot-set",
                        "Phase 2: Repeated hot set workload",
                        generator.repeatedHotSet(
                                HOT_SET_REQUESTS,
                                HOT_SET_SIZE)),

                new WorkloadPhase(
                        "highly-skewed",
                        "Phase 3: Highly skewed workload",
                        generator.highlySkewed(
                                SKEWED_REQUESTS,
                                HOT_SET_SIZE,
                                SKEWED_HOT_SET_PROBABILITY)),

                new WorkloadPhase(
                        "sequential-scan",
                        "Phase 4: Sequential scan workload",
                        generator.sequentialScan(SEQUENTIAL_REQUESTS)),

                new WorkloadPhase(
                        "changing",
                        "Phase 5: Changing workload",
                        generator.changingWorkload(
                                CHANGING_REQUESTS,
                                HOT_SET_SIZE,
                                HOT_SET_PROBABILITY)));
    }

    private static List<WorkloadPhase> createContinuousWorkloadPhases(
            ProductCatalog catalog) {

        ProductWorkloadGenerator.WorkloadSequence sequence =
                new ProductWorkloadGenerator(catalog, WORKLOAD_SEED)
                        .newWorkloadSequence();

        return List.of(
                new WorkloadPhase(
                        "uniform",
                        "Phase 1: Uniform workload",
                        sequence.uniformAccess(UNIFORM_REQUESTS)),

                new WorkloadPhase(
                        "hot-set",
                        "Phase 2: Repeated hot set workload",
                        sequence.repeatedHotSet(
                                HOT_SET_REQUESTS,
                                HOT_SET_SIZE)),

                new WorkloadPhase(
                        "highly-skewed",
                        "Phase 3: Highly skewed workload",
                        sequence.highlySkewed(
                                SKEWED_REQUESTS,
                                HOT_SET_SIZE,
                                SKEWED_HOT_SET_PROBABILITY)),

                new WorkloadPhase(
                        "sequential-scan",
                        "Phase 4: Sequential scan workload",
                        sequence.sequentialScan(SEQUENTIAL_REQUESTS)),

                new WorkloadPhase(
                        "changing",
                        "Phase 5: Changing workload",
                        sequence.changingWorkload(
                                CHANGING_REQUESTS,
                                HOT_SET_SIZE,
                                HOT_SET_PROBABILITY)));
    }

    private static void validateCatalogue(ProductCatalog catalog) {
        if (catalog.size() <= CACHE_CAPACITY) {
            throw new IllegalStateException(
                    "Product catalogue must contain more products than cache capacity");
        }
    }

    private static void runPhase(
            AdaptiveCache<String, Product> cache,
            WorkloadPhase phase) {

        long hits = 0;
        long misses = 0;
        long puts = 0;

        PerformanceReport reportBefore = cache.getPerformanceReport();

        System.out.println("\n----------------------------------------");
        System.out.println(phase.name());
        System.out.println("----------------------------------------");

        for (CacheOperation<String, Product> operation : phase.operations()) {

            ReplacementPolicyType previousPolicy = cache.getActivePolicyType();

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

        System.out.println("Requests: " + phase.operations().size());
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

    private static void printBanner(String mode) {
        System.out.println("========================================");
        System.out.println("               CacheMorph");
        System.out.println("             " + mode);
        System.out.println("========================================");
    }

    private record WorkloadPhase(
            String id,
            String name,
            List<CacheOperation<String, Product>> operations) {

        private WorkloadPhase{operations=List.copyOf(operations);}
    }
}
