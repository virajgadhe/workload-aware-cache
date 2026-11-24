package io.github.virajgadhe.cachemorph.product;

import io.github.virajgadhe.cachemorph.benchmark.CacheOperation;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Random;
import java.util.Set;
import java.util.function.IntUnaryOperator;

public final class ProductWorkloadGenerator {

    private static final double DEFAULT_WRITE_PROBABILITY = 0.10;

    private final List<Product> products;
    private final long seed;
    private final double writeProbability;

    public ProductWorkloadGenerator(ProductCatalog catalog, long seed) {
        this(catalog, seed, DEFAULT_WRITE_PROBABILITY);
    }

    public ProductWorkloadGenerator(
            ProductCatalog catalog,
            long seed,
            double writeProbability) {

        Objects.requireNonNull(catalog, "Product catalogue cannot be null");
        validateProbability(writeProbability);

        this.products = catalog.getProducts();
        this.seed = seed;
        this.writeProbability = writeProbability;
    }

    public List<CacheOperation<String, Product>> uniformAccess(
            int operationCount) {

        return uniformAccess(operationCount, new GenerationState(seed));
    }

    public List<CacheOperation<String, Product>> repeatedHotSet(
            int operationCount,
            int hotSetSize) {

        return repeatedHotSet(
                operationCount,
                hotSetSize,
                new GenerationState(seed));
    }

    public List<CacheOperation<String, Product>> highlySkewed(
            int operationCount,
            int hotSetSize,
            double hotSetProbability) {

        return highlySkewed(
                operationCount,
                hotSetSize,
                hotSetProbability,
                new GenerationState(seed));
    }

    public List<CacheOperation<String, Product>> sequentialScan(
            int operationCount) {

        return sequentialScan(operationCount, new GenerationState(seed));
    }

    public List<CacheOperation<String, Product>> changingWorkload(
            int operationCount,
            int hotSetSize,
            double hotSetProbability) {

        return changingWorkload(
                operationCount,
                hotSetSize,
                hotSetProbability,
                new GenerationState(seed));
    }

    public WorkloadSequence newWorkloadSequence() {
        return new WorkloadSequence();
    }

    public final class WorkloadSequence {

        private final GenerationState state;

        private WorkloadSequence() {
            this.state = new GenerationState(seed);
        }

        public List<CacheOperation<String, Product>> uniformAccess(
                int operationCount) {

            return ProductWorkloadGenerator.this.uniformAccess(
                    operationCount,
                    state);
        }

        public List<CacheOperation<String, Product>> repeatedHotSet(
                int operationCount,
                int hotSetSize) {

            return ProductWorkloadGenerator.this.repeatedHotSet(
                    operationCount,
                    hotSetSize,
                    state);
        }

        public List<CacheOperation<String, Product>> highlySkewed(
                int operationCount,
                int hotSetSize,
                double hotSetProbability) {

            return ProductWorkloadGenerator.this.highlySkewed(
                    operationCount,
                    hotSetSize,
                    hotSetProbability,
                    state);
        }

        public List<CacheOperation<String, Product>> sequentialScan(
                int operationCount) {

            return ProductWorkloadGenerator.this.sequentialScan(
                    operationCount,
                    state);
        }

        public List<CacheOperation<String, Product>> changingWorkload(
                int operationCount,
                int hotSetSize,
                double hotSetProbability) {

            return ProductWorkloadGenerator.this.changingWorkload(
                    operationCount,
                    hotSetSize,
                    hotSetProbability,
                    state);
        }
    }

    private List<CacheOperation<String, Product>> uniformAccess(
            int operationCount,
            GenerationState state) {

        validateOperationCount(operationCount);

        return generate(
                operationCount,
                index -> state.random.nextInt(products.size()),
                state);
    }

    private List<CacheOperation<String, Product>> repeatedHotSet(
            int operationCount,
            int hotSetSize,
            GenerationState state) {

        validateOperationCount(operationCount);
        validateHotSetSize(hotSetSize);

        return generate(
                operationCount,
                index -> state.random.nextInt(hotSetSize),
                state);
    }

    private List<CacheOperation<String, Product>> highlySkewed(
            int operationCount,
            int hotSetSize,
            double hotSetProbability,
            GenerationState state) {

        validateOperationCount(operationCount);
        validateHotSetSize(hotSetSize);
        validateProbability(hotSetProbability);

        return generate(
                operationCount,
                index -> chooseSkewedProduct(
                        hotSetSize,
                        hotSetProbability,
                        state),
                state);
    }

    private List<CacheOperation<String, Product>> sequentialScan(
            int operationCount,
            GenerationState state) {

        validateOperationCount(operationCount);

        return generate(
                operationCount,
                index -> index % products.size(),
                state);
    }

    private List<CacheOperation<String, Product>> changingWorkload(
            int operationCount,
            int hotSetSize,
            double hotSetProbability,
            GenerationState state) {

        validateOperationCount(operationCount);
        validateHotSetSize(hotSetSize);
        validateProbability(hotSetProbability);

        int uniformPhaseEnd = operationCount / 3;
        int skewedPhaseEnd = (int) ((long) operationCount * 2 / 3);

        return generate(operationCount, index -> {

            if (index < uniformPhaseEnd) {
                return state.random.nextInt(products.size());
            }

            if (index < skewedPhaseEnd) {
                return chooseSkewedProduct(
                        hotSetSize,
                        hotSetProbability,
                        state);
            }

            return (index - skewedPhaseEnd) % products.size();
        }, state);
    }

    private List<CacheOperation<String, Product>> generate(
            int operationCount,
            IntUnaryOperator productIndexSelector,
            GenerationState state) {

        List<CacheOperation<String, Product>> operations =
                new ArrayList<>(operationCount);

        for (int i = 0; i < operationCount; i++) {

            int productIndex = productIndexSelector.applyAsInt(i);

            if (productIndex < 0 || productIndex >= products.size()) {
                throw new IllegalStateException(
                        "Generated product index is outside the catalogue");
            }

            Product product = products.get(productIndex);

            boolean firstEncounter =
                    state.initializedProductIds.add(product.id());

            if (firstEncounter
                    || state.random.nextDouble() < writeProbability) {
                operations.add(
                        CacheOperation.put(product.id(), product));
            } else {
                operations.add(
                        CacheOperation.get(product.id()));
            }
        }

        return List.copyOf(operations);
    }

    private int chooseSkewedProduct(
            int hotSetSize,
            double hotSetProbability,
            GenerationState state) {

        if (state.random.nextDouble() < hotSetProbability) {
            return state.random.nextInt(hotSetSize);
        }

        return hotSetSize
                + state.random.nextInt(products.size() - hotSetSize);
    }

    private void validateOperationCount(int operationCount) {
        if (operationCount < 0) {
            throw new IllegalArgumentException(
                    "Operation count cannot be negative");
        }
    }

    private void validateHotSetSize(int hotSetSize) {
        if (hotSetSize <= 0 || hotSetSize >= products.size()) {
            throw new IllegalArgumentException(
                    "Hot set size must be positive and smaller than the catalogue");
        }
    }

    private void validateProbability(double probability) {
        if (!Double.isFinite(probability)
                || probability < 0.0
                || probability > 1.0) {

            throw new IllegalArgumentException(
                    "Probability must be between 0.0 and 1.0");
        }
    }

    private static final class GenerationState {

        private final Random random;
        private final Set<String> initializedProductIds = new HashSet<>();

        private GenerationState(long seed) {
            this.random = new Random(seed);
        }
    }
}
