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
    private final Random random;
    private final double writeProbability;
    private final Set<String> initializedProductIds = new HashSet<>();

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
        this.random = new Random(seed);
        this.writeProbability = writeProbability;
    }

    public List<CacheOperation<String, Product>> uniformAccess(
            int operationCount) {

        validateOperationCount(operationCount);

        return generate(
                operationCount,
                index -> random.nextInt(products.size()));
    }

    public List<CacheOperation<String, Product>> repeatedHotSet(
            int operationCount,
            int hotSetSize) {

        validateOperationCount(operationCount);
        validateHotSetSize(hotSetSize);

        return generate(
                operationCount,
                index -> random.nextInt(hotSetSize));
    }

    public List<CacheOperation<String, Product>> highlySkewed(
            int operationCount,
            int hotSetSize,
            double hotSetProbability) {

        validateOperationCount(operationCount);
        validateHotSetSize(hotSetSize);
        validateProbability(hotSetProbability);

        return generate(
                operationCount,
                index -> chooseSkewedProduct(hotSetSize, hotSetProbability));
    }

    public List<CacheOperation<String, Product>> sequentialScan(
            int operationCount) {

        validateOperationCount(operationCount);

        return generate(
                operationCount,
                index -> index % products.size());
    }

    public List<CacheOperation<String, Product>> changingWorkload(
            int operationCount,
            int hotSetSize,
            double hotSetProbability) {

        validateOperationCount(operationCount);
        validateHotSetSize(hotSetSize);
        validateProbability(hotSetProbability);

        int uniformPhaseEnd = operationCount / 3;
        int skewedPhaseEnd = (int) ((long) operationCount * 2 / 3);

        return generate(operationCount, index -> {

            if (index < uniformPhaseEnd) {
                return random.nextInt(products.size());
            }

            if (index < skewedPhaseEnd) {
                return chooseSkewedProduct(
                        hotSetSize,
                        hotSetProbability);
            }

            return (index - skewedPhaseEnd) % products.size();
        });
    }

    private List<CacheOperation<String, Product>> generate(
            int operationCount,
            IntUnaryOperator productIndexSelector) {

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
                    initializedProductIds.add(product.id());

            if (firstEncounter || random.nextDouble() < writeProbability) {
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
            double hotSetProbability) {

        if (random.nextDouble() < hotSetProbability) {
            return random.nextInt(hotSetSize);
        }

        return hotSetSize
                + random.nextInt(products.size() - hotSetSize);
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
}
