package io.github.virajgadhe.cachemorph.benchmark;

import io.github.virajgadhe.cachemorph.adaptive.AdaptiveCache;
import io.github.virajgadhe.cachemorph.adaptive.AdaptiveControllerConfig;
import io.github.virajgadhe.cachemorph.cache.CacheEngine;
import io.github.virajgadhe.cachemorph.cache.FifoPolicy;
import io.github.virajgadhe.cachemorph.cache.LfuPolicy;
import io.github.virajgadhe.cachemorph.cache.LruPolicy;
import io.github.virajgadhe.cachemorph.cache.ReplacementPolicy;
import io.github.virajgadhe.cachemorph.cache.ReplacementPolicyType;
import io.github.virajgadhe.cachemorph.performance.PerformanceAnalyzer;
import io.github.virajgadhe.cachemorph.performance.PerformanceReport;

import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

public final class ExperimentalEvaluation {

    public static final int SCHEMA_VERSION = 1;
    public static final double TARGET_GAP = 0.02;

    private static final List<PolicyBenchmarkResult.Strategy> STRATEGIES =
            List.of(PolicyBenchmarkResult.Strategy.values());

    private final ObjectMapper objectMapper;

    public ExperimentalEvaluation() {
        this.objectMapper = new ObjectMapper();
    }

    public Report evaluate(Config config) {

        Objects.requireNonNull(config, "Experiment configuration cannot be null");

        List<CombinationReport> calibrationCombinations =
                gather(config, Split.CALIBRATION, config.calibrationSeeds());

        List<BaselineSelection> frozenBaseline =
                selectFrozenBaseline(calibrationCombinations);

        SplitReport calibration = new SplitReport(
                Split.CALIBRATION,
                calibrationCombinations,
                aggregate(calibrationCombinations, frozenBaseline));

        List<CombinationReport> heldOutCombinations =
                gather(config, Split.HELD_OUT, config.heldOutSeeds());

        SplitReport heldOut = new SplitReport(
                Split.HELD_OUT,
                heldOutCombinations,
                aggregate(heldOutCombinations, frozenBaseline));

        return new Report(
                SCHEMA_VERSION,
                Instant.now().toString(),
                config,
                frozenBaseline,
                calibration,
                heldOut,
                conclude(heldOut));
    }

    public void writeTo(
            Path path,
            Report report) throws IOException {

        Objects.requireNonNull(path, "Output path cannot be null");
        Objects.requireNonNull(report, "Evaluation report cannot be null");

        Path parent = path.toAbsolutePath().getParent();

        if (parent != null) {
            Files.createDirectories(parent);
        }

        Files.writeString(
                path,
                objectMapper.writerWithDefaultPrettyPrinter()
                        .writeValueAsString(report),
                StandardCharsets.UTF_8);
    }

    private List<CombinationReport> gather(
            Config config,
            Split split,
            List<Long> seeds) {

        List<CombinationReport> combinations = new ArrayList<>();

        for (int capacity : config.cacheCapacities()) {
            for (WorkloadType workload : WorkloadType.values()) {
                for (long seed : seeds) {
                    combinations.add(runCombination(
                            config,
                            split,
                            workload,
                            capacity,
                            seed));
                }
            }
        }

        return List.copyOf(combinations);
    }

    private CombinationReport runCombination(
            Config config,
            Split split,
            WorkloadType workload,
            int capacity,
            long seed) {

        List<CacheOperation<String, Integer>> trace = workload.generate(
                config.requestsPerWorkload(),
                config.keySpaceSize(),
                config.hotKeyCount(),
                config.hotKeyProbability(),
                seed);

        List<StrategyReport> strategies = new ArrayList<>();

        for (PolicyBenchmarkResult.Strategy strategy : STRATEGIES) {
            strategies.add(runStrategy(config, trace, strategy, capacity));
        }

        return new CombinationReport(
                split,
                workload,
                capacity,
                seed,
                trace.size(),
                strategies);
    }

    private StrategyReport runStrategy(
            Config config,
            List<CacheOperation<String, Integer>> trace,
            PolicyBenchmarkResult.Strategy strategy,
            int capacity) {

        List<Double> hitRatios = new ArrayList<>();
        List<Long> executionNanos = new ArrayList<>();
        List<ReplacementPolicyType> finalPolicies = new ArrayList<>();
        List<Double> switchCounts = new ArrayList<>();

        int totalRounds = config.warmupRounds() + config.measurementRounds();

        for (int round = 0; round < totalRounds; round++) {

            RunOutcome outcome = execute(
                    trace, strategy, capacity, config);

            if (round < config.warmupRounds()) {
                continue;
            }

            hitRatios.add(outcome.hitRatio());
            executionNanos.add(outcome.executionNanos());
            finalPolicies.add(outcome.finalPolicy());
            switchCounts.add((double) outcome.successfulSwitches());
        }

        DescriptiveStats hitStats = DescriptiveStats.of(hitRatios);
        DescriptiveStats timingStats = DescriptiveStats.ofLongs(executionNanos);

        return new StrategyReport(
                strategy.name(),
                modalPolicy(finalPolicies).name(),
                hitStats.mean(),
                hitStats.ci95(),
                List.copyOf(hitRatios),
                timingStats.mean(),
                timingStats.ci95(),
                List.copyOf(executionNanos),
                switchCounts.stream()
                        .mapToDouble(Double::doubleValue)
                        .average()
                        .orElse(0.0));
    }

    private RunOutcome execute(
            List<CacheOperation<String, Integer>> trace,
            PolicyBenchmarkResult.Strategy strategy,
            int capacity,
            Config config) {

        if (strategy == PolicyBenchmarkResult.Strategy.ADAPTIVE) {
            return executeAdaptive(trace, capacity, config);
        }

        PerformanceAnalyzer performanceAnalyzer = new PerformanceAnalyzer();

        CacheEngine<String, Integer> cache = new CacheEngine<>(
                capacity,
                policy(strategy),
                event -> {
                },
                performanceAnalyzer);

        long startNanos = System.nanoTime();
        replay(trace, cache::get, cache::put);
        long executionNanos = System.nanoTime() - startNanos;

        PerformanceReport report = performanceAnalyzer.getCurrentReport();

        return new RunOutcome(
                report.getHitRatio(),
                executionNanos,
                cache.getActivePolicyType(),
                report.getSuccessfulSwitchCount());
    }

    private RunOutcome executeAdaptive(
            List<CacheOperation<String, Integer>> trace,
            int capacity,
            Config config) {

        AdaptiveCache<String, Integer> cache = new AdaptiveCache<>(
                capacity,
                config.windowCapacity(),
                new FifoPolicy<>(),
                config.toControllerConfig());

        long startNanos = System.nanoTime();
        replay(trace, cache::get, cache::put);
        long executionNanos = System.nanoTime() - startNanos;

        PerformanceReport report = cache.getPerformanceReport();

        return new RunOutcome(
                report.getHitRatio(),
                executionNanos,
                cache.getActivePolicyType(),
                report.getSuccessfulSwitchCount());
    }

    private ReplacementPolicy<String, Integer> policy(
            PolicyBenchmarkResult.Strategy strategy) {

        return switch (strategy) {
            case FIFO -> new FifoPolicy<>();
            case LRU -> new LruPolicy<>();
            case LFU -> new LfuPolicy<>();
            case ADAPTIVE -> throw new IllegalArgumentException(
                    "Adaptive strategy uses AdaptiveCache");
        };
    }

    private static void replay(
            List<CacheOperation<String, Integer>> trace,
            Consumer<String> getOperation,
            BiConsumer<String, Integer> putOperation) {

        for (CacheOperation<String, Integer> operation : trace) {
            if (operation.type() == CacheOperation.Type.GET) {
                getOperation.accept(operation.key());
            } else {
                putOperation.accept(operation.key(), operation.value());
            }
        }
    }

    private ReplacementPolicyType modalPolicy(
            List<ReplacementPolicyType> policies) {

        Map<ReplacementPolicyType, Integer> counts =
                new EnumMap<>(ReplacementPolicyType.class);

        for (ReplacementPolicyType policy : policies) {
            counts.merge(policy, 1, Integer::sum);
        }

        return counts.entrySet().stream()
                .max(Map.Entry.comparingByValue())
                .map(Map.Entry::getKey)
                .orElseThrow();
    }

    private List<BaselineSelection> selectFrozenBaseline(
            List<CombinationReport> combinations) {

        List<BaselineSelection> selections = new ArrayList<>();

        for (String key : groupKeys(combinations)) {
            String[] parts = key.split("\\|");
            WorkloadType workload = WorkloadType.valueOf(parts[0]);
            int capacity = Integer.parseInt(parts[1]);

            List<CombinationReport> group = group(combinations, workload, capacity);

            PolicyBenchmarkResult.Strategy best = null;
            double bestMean = Double.NEGATIVE_INFINITY;

            for (PolicyBenchmarkResult.Strategy strategy : STRATEGIES) {
                if (strategy == PolicyBenchmarkResult.Strategy.ADAPTIVE) {
                    continue;
                }

                double mean = group.stream()
                        .mapToDouble(combination -> strategyMean(combination, strategy))
                        .average()
                        .orElse(0.0);

                if (mean > bestMean) {
                    bestMean = mean;
                    best = strategy;
                }
            }

            selections.add(new BaselineSelection(workload, capacity, best, bestMean));
        }

        return List.copyOf(selections);
    }

    private List<AggregateReport> aggregate(
            List<CombinationReport> combinations,
            List<BaselineSelection> frozenBaseline) {

        List<AggregateReport> aggregates = new ArrayList<>();

        for (String key : groupKeys(combinations)) {
            String[] parts = key.split("\\|");
            WorkloadType workload = WorkloadType.valueOf(parts[0]);
            int capacity = Integer.parseInt(parts[1]);

            List<CombinationReport> group = group(combinations, workload, capacity);

            List<StrategyAggregate> strategies = new ArrayList<>();

            for (PolicyBenchmarkResult.Strategy strategy : STRATEGIES) {
                List<Double> seedMeans = group.stream()
                        .map(combination -> strategyMean(combination, strategy))
                        .toList();

                DescriptiveStats stats = DescriptiveStats.of(seedMeans);

                strategies.add(new StrategyAggregate(
                        strategy.name(),
                        stats.sampleCount(),
                        stats.mean(),
                        stats.ci95()));
            }

            PolicyBenchmarkResult.Strategy bestFixed =
                    frozenBaseline == null
                            ? selectBestFixed(strategies)
                            : frozenBaselineFor(frozenBaseline, workload, capacity);

            List<Double> gaps = new ArrayList<>();

            for (CombinationReport combination : group) {
                gaps.add(
                        strategyMean(combination, PolicyBenchmarkResult.Strategy.ADAPTIVE)
                                - strategyMean(combination, bestFixed));
            }

            DescriptiveStats gapStats = DescriptiveStats.of(gaps);

            long withinTarget = gaps.stream()
                    .filter(gap -> gap >= -TARGET_GAP)
                    .count();

            long wins = gaps.stream().filter(gap -> gap > 0.005).count();
            long losses = gaps.stream().filter(gap -> gap < -0.005).count();
            long ties = gaps.size() - wins - losses;

            aggregates.add(new AggregateReport(
                    workload,
                    capacity,
                    group.size(),
                    strategies,
                    bestFixed.name(),
                    gapStats.mean(),
                    gapStats.ci95(),
                    List.copyOf(gaps),
                    gapStats.minimum(),
                    gapStats.maximum(),
                    withinTarget,
                    gaps.size(),
                    wins,
                    ties,
                    losses));
        }

        return List.copyOf(aggregates);
    }

    private PolicyBenchmarkResult.Strategy selectBestFixed(
            List<StrategyAggregate> strategies) {

        return strategies.stream()
                .filter(aggregate -> !PolicyBenchmarkResult.Strategy
                        .valueOf(aggregate.strategy())
                        .equals(PolicyBenchmarkResult.Strategy.ADAPTIVE))
                .max((first, second) -> Double.compare(
                        first.meanHitRatio(), second.meanHitRatio()))
                .map(aggregate -> PolicyBenchmarkResult.Strategy
                        .valueOf(aggregate.strategy()))
                .orElseThrow();
    }

    private PolicyBenchmarkResult.Strategy frozenBaselineFor(
            List<BaselineSelection> frozenBaseline,
            WorkloadType workload,
            int capacity) {

        return frozenBaseline.stream()
                .filter(selection -> selection.workload() == workload
                        && selection.capacity() == capacity)
                .map(BaselineSelection::strategy)
                .findFirst()
                .orElseThrow();
    }

    private double strategyMean(
            CombinationReport combination,
            PolicyBenchmarkResult.Strategy strategy) {

        return combination.strategies().stream()
                .filter(report -> report.strategy().equals(strategy.name()))
                .mapToDouble(StrategyReport::meanHitRatio)
                .findFirst()
                .orElseThrow();
    }

    private List<String> groupKeys(List<CombinationReport> combinations) {

        Map<String, Boolean> keys = new LinkedHashMap<>();

        for (CombinationReport combination : combinations) {
            keys.put(
                    combination.workload().name()
                            + "|"
                            + combination.capacity(),
                    true);
        }

        return List.copyOf(keys.keySet());
    }

    private List<CombinationReport> group(
            List<CombinationReport> combinations,
            WorkloadType workload,
            int capacity) {

        return combinations.stream()
                .filter(combination -> combination.workload() == workload
                        && combination.capacity() == capacity)
                .toList();
    }

    private Conclusion conclude(SplitReport heldOut) {

        long total = heldOut.aggregates().size();
        long within = heldOut.aggregates().stream()
                .filter(aggregate -> aggregate.meanGap()
                        >= -TARGET_GAP)
                .count();

        List<Double> allGaps = heldOut.aggregates().stream()
                .flatMap(aggregate -> aggregate.seedGaps().stream())
                .toList();

        DescriptiveStats stats = DescriptiveStats.of(allGaps);

        boolean withinTarget = within == total;
        boolean averageWithinTarget = stats.mean() >= -TARGET_GAP;

        return new Conclusion(
                withinTarget,
                averageWithinTarget,
                within,
                total,
                TARGET_GAP,
                stats.mean(),
                stats.ci95(),
                withinTarget
                        ? "ADAPTIVE_WITHIN_TARGET_ON_HELD_OUT"
                        : averageWithinTarget
                        ? "ADAPTIVE_WITHIN_TARGET_ON_AVERAGE_WITH_VARIANCE"
                        : "ADAPTIVE_OUTSIDE_TARGET_ON_HELD_OUT");
    }

    public record Config(
            int requestsPerWorkload,
            int keySpaceSize,
            int hotKeyCount,
            double hotKeyProbability,
            int windowCapacity,
            List<Integer> cacheCapacities,
            List<Long> calibrationSeeds,
            List<Long> heldOutSeeds,
            int warmupRounds,
            int measurementRounds,
            double lfuConcentrationThreshold,
            double lruReuseRateThreshold,
            int requiredObservationCycles,
            double minimumImprovementMargin,
            int minimumEvidenceObservations,
            int cooldownEvaluations,
            int evaluationInterval,
            double maxSwitchOverheadFraction) {

        public Config {
            if (requestsPerWorkload <= 0) {
                throw new IllegalArgumentException(
                        "Requests per workload must be positive");
            }

            if (keySpaceSize <= 0) {
                throw new IllegalArgumentException(
                        "Key space size must be positive");
            }

            if (hotKeyCount <= 0 || hotKeyCount >= keySpaceSize) {
                throw new IllegalArgumentException(
                        "Hot key count must be positive and smaller than key space");
            }

            if (!Double.isFinite(hotKeyProbability)
                    || hotKeyProbability < 0.0
                    || hotKeyProbability > 1.0) {
                throw new IllegalArgumentException(
                        "Hot key probability must be between 0.0 and 1.0");
            }

            if (windowCapacity <= 0) {
                throw new IllegalArgumentException(
                        "Window capacity must be positive");
            }

            if (cacheCapacities == null
                    || cacheCapacities.isEmpty()
                    || cacheCapacities.stream().anyMatch(capacity -> capacity <= 0)) {
                throw new IllegalArgumentException(
                        "At least one positive cache capacity is required");
            }

            if (calibrationSeeds == null || calibrationSeeds.isEmpty()) {
                throw new IllegalArgumentException(
                        "At least one calibration seed is required");
            }

            if (heldOutSeeds == null || heldOutSeeds.isEmpty()) {
                throw new IllegalArgumentException(
                        "At least one held-out seed is required");
            }

            if (warmupRounds < 0 || measurementRounds <= 0) {
                throw new IllegalArgumentException(
                        "Warm-up must be non-negative and measurement rounds positive");
            }

            cacheCapacities = List.copyOf(cacheCapacities);
            calibrationSeeds = List.copyOf(calibrationSeeds);
            heldOutSeeds = List.copyOf(heldOutSeeds);
        }

        public static Config defaults() {
            return new Config(
                    50_000,
                    2_000,
                    4,
                    0.80,
                    64,
                    List.of(32, 128, 512),
                    LongStreams.range(1, 11),
                    LongStreams.range(1_001, 1_021),
                    3,
                    10,
                    0.50,
                    0.50,
                    1,
                    0.02,
                    2,
                    0,
                    0,
                    0.05);
        }

        public AdaptiveControllerConfig toControllerConfig() {
            return new AdaptiveControllerConfig(
                    lfuConcentrationThreshold,
                    lruReuseRateThreshold,
                    requiredObservationCycles,
                    minimumImprovementMargin,
                    minimumEvidenceObservations,
                    cooldownEvaluations,
                    evaluationInterval,
                    maxSwitchOverheadFraction);
        }

        public long totalSeeds() {
            return calibrationSeeds.size() + heldOutSeeds.size();
        }
    }

    public enum Split {
        CALIBRATION,
        HELD_OUT
    }

    public enum WorkloadType {

        UNIFORM_ACCESS {
            @Override
            List<CacheOperation<String, Integer>> generate(
                    int requests,
                    int keySpace,
                    int hotKeyCount,
                    double hotKeyProbability,
                    long seed) {

                return WorkloadGenerator.uniformAccess(requests, keySpace, seed);
            }
        },
        HOT_KEY_ACCESS {
            @Override
            List<CacheOperation<String, Integer>> generate(
                    int requests,
                    int keySpace,
                    int hotKeyCount,
                    double hotKeyProbability,
                    long seed) {

                return WorkloadGenerator.hotKeyAccess(
                        requests,
                        keySpace,
                        hotKeyCount,
                        hotKeyProbability,
                        seed);
            }
        },
        SEQUENTIAL_ACCESS {
            @Override
            List<CacheOperation<String, Integer>> generate(
                    int requests,
                    int keySpace,
                    int hotKeyCount,
                    double hotKeyProbability,
                    long seed) {

                return WorkloadGenerator.sequentialAccess(requests, keySpace);
            }
        },
        PHASE_CHANGING_ACCESS {
            @Override
            List<CacheOperation<String, Integer>> generate(
                    int requests,
                    int keySpace,
                    int hotKeyCount,
                    double hotKeyProbability,
                    long seed) {

                return WorkloadGenerator.phaseChangingAccess(
                        requests,
                        keySpace,
                        hotKeyProbability,
                        seed);
            }
        };

        abstract List<CacheOperation<String, Integer>> generate(
                int requests,
                int keySpace,
                int hotKeyCount,
                double hotKeyProbability,
                long seed);
    }

    public record Report(
            int schemaVersion,
            String generatedAt,
            Config config,
            List<BaselineSelection> frozenBaseline,
            SplitReport calibration,
            SplitReport heldOut,
            Conclusion conclusion) {
    }

    public record BaselineSelection(
            WorkloadType workload,
            int capacity,
            PolicyBenchmarkResult.Strategy strategy,
            double calibrationMeanHitRatio) {
    }

    public record SplitReport(
            Split split,
            List<CombinationReport> combinations,
            List<AggregateReport> aggregates) {
    }

    public record CombinationReport(
            Split split,
            WorkloadType workload,
            int capacity,
            long seed,
            int requestCount,
            List<StrategyReport> strategies) {
    }

    public record StrategyReport(
            String strategy,
            String modalFinalPolicy,
            double meanHitRatio,
            double hitRatioCi95,
            List<Double> hitRatioSamples,
            double meanExecutionNanos,
            double executionCi95Nanos,
            List<Long> executionSamplesNanos,
            double meanSuccessfulSwitches) {
    }

    public record StrategyAggregate(
            String strategy,
            long sampleCount,
            double meanHitRatio,
            double ci95HitRatio) {
    }

    public record AggregateReport(
            WorkloadType workload,
            int capacity,
            long sampleCount,
            List<StrategyAggregate> strategies,
            String bestFixedStrategy,
            double meanGap,
            double meanGapCi95,
            List<Double> seedGaps,
            double minimumGap,
            double maximumGap,
            long withinTargetSeeds,
            long totalSeeds,
            long wins,
            long ties,
            long losses) {
    }

    public record Conclusion(
            boolean withinTarget,
            boolean averageWithinTarget,
            long aggregatesWithinTarget,
            long totalAggregates,
            double targetGap,
            double meanGap,
            double meanGapCi95,
            String verdict) {
    }

    private record RunOutcome(
            double hitRatio,
            long executionNanos,
            ReplacementPolicyType finalPolicy,
            long successfulSwitches) {
    }

    private static final class DescriptiveStats {

        private final List<Double> samples;

        private DescriptiveStats(List<Double> samples) {
            this.samples = samples;
        }

        private static DescriptiveStats of(List<Double> values) {
            return new DescriptiveStats(
                    values.stream()
                            .filter(Objects::nonNull)
                            .toList());
        }

        private static DescriptiveStats ofLongs(List<Long> values) {
            return new DescriptiveStats(
                    values.stream()
                            .map(Long::doubleValue)
                            .toList());
        }

        private long sampleCount() {
            return samples.size();
        }

        private double mean() {
            return samples.stream()
                    .mapToDouble(Double::doubleValue)
                    .average()
                    .orElse(0.0);
        }

        private double minimum() {
            return samples.stream()
                    .mapToDouble(Double::doubleValue)
                    .min()
                    .orElse(0.0);
        }

        private double maximum() {
            return samples.stream()
                    .mapToDouble(Double::doubleValue)
                    .max()
                    .orElse(0.0);
        }

        private double ci95() {
            if (samples.size() < 2) {
                return 0.0;
            }

            double mean = mean();

            double variance = samples.stream()
                    .mapToDouble(value -> Math.pow(value - mean, 2))
                    .sum()
                    / (samples.size() - 1);

            double standardError = Math.sqrt(variance / samples.size());

            return tCritical(samples.size() - 1) * standardError;
        }

        private static double tCritical(int degreesOfFreedom) {
            double[] table = {
                    12.706, 4.303, 3.182, 2.776, 2.571, 2.447, 2.365,
                    2.306, 2.262, 2.228, 2.201, 2.179, 2.160, 2.145,
                    2.131, 2.120, 2.110, 2.101, 2.093, 2.086, 2.080,
                    2.074, 2.069, 2.064, 2.060, 2.056, 2.052, 2.048,
                    2.045, 2.042
            };

            if (degreesOfFreedom <= 0) {
                return 0.0;
            }

            if (degreesOfFreedom <= table.length) {
                return table[degreesOfFreedom - 1];
            }

            return 1.96;
        }
    }

    private static final class LongStreams {

        private LongStreams() {
        }

        private static List<Long> range(long startInclusive, long endExclusive) {
            return java.util.stream.LongStream
                    .range(startInclusive, endExclusive)
                    .boxed()
                    .toList();
        }
    }
}
