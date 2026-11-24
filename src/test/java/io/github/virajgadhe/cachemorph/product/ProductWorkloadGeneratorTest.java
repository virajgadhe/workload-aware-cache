package io.github.virajgadhe.cachemorph.product;

import io.github.virajgadhe.cachemorph.benchmark.CacheOperation;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProductWorkloadGeneratorTest {

    @Test
    void sameSeedAndSameCallsProduceIdenticalTraces() {

        ProductCatalog catalog = ProductCatalog.standard();

        ProductWorkloadGenerator first =
                new ProductWorkloadGenerator(catalog, 42L);

        ProductWorkloadGenerator second =
                new ProductWorkloadGenerator(catalog, 42L);

        assertEquals(
                first.uniformAccess(100),
                second.uniformAccess(100));

        assertEquals(
                first.repeatedHotSet(100, 4),
                second.repeatedHotSet(100, 4));

        assertEquals(
                first.highlySkewed(100, 4, 0.85),
                second.highlySkewed(100, 4, 0.85));

        assertEquals(
                first.changingWorkload(90, 4, 0.85),
                second.changingWorkload(90, 4, 0.85));
    }

    @Test
    void independentWorkloadsDoNotDependOnExecutionOrder() {

        ProductCatalog catalog = ProductCatalog.standard();

        ProductWorkloadGenerator first =
                new ProductWorkloadGenerator(catalog, 123L);

        List<CacheOperation<String, Product>> uniform =
                first.uniformAccess(80);

        List<CacheOperation<String, Product>> hotSet =
                first.repeatedHotSet(80, 4);

        List<CacheOperation<String, Product>> skewed =
                first.highlySkewed(80, 4, 0.85);

        List<CacheOperation<String, Product>> sequential =
                first.sequentialScan(80);

        List<CacheOperation<String, Product>> changing =
                first.changingWorkload(90, 4, 0.85);

        ProductWorkloadGenerator second =
                new ProductWorkloadGenerator(catalog, 123L);

        assertEquals(
                changing,
                second.changingWorkload(90, 4, 0.85));

        assertEquals(
                sequential,
                second.sequentialScan(80));

        assertEquals(
                skewed,
                second.highlySkewed(80, 4, 0.85));

        assertEquals(
                hotSet,
                second.repeatedHotSet(80, 4));

        assertEquals(
                uniform,
                second.uniformAccess(80));

        assertEquals(uniform, first.uniformAccess(80));
        assertEquals(hotSet, first.repeatedHotSet(80, 4));
        assertEquals(skewed, first.highlySkewed(80, 4, 0.85));
        assertEquals(sequential, first.sequentialScan(80));
        assertEquals(changing, first.changingWorkload(90, 4, 0.85));
    }

    @Test
    void independentGenerationResetsFirstUseTrackingBetweenWorkloads() {

        ProductCatalog catalog = ProductCatalog.standard();

        ProductWorkloadGenerator generator =
                new ProductWorkloadGenerator(catalog, 125L);

        generator.uniformAccess(200);

        List<CacheOperation<String, Product>> sequential =
                generator.sequentialScan(catalog.size());

        assertTrue(sequential.stream().allMatch(
                operation -> operation.type() == CacheOperation.Type.PUT));
    }

    @Test
    void continuousWorkloadSequencePreservesStateAcrossCalls() {

        ProductCatalog catalog = ProductCatalog.standard();

        ProductWorkloadGenerator.WorkloadSequence sequence =
                new ProductWorkloadGenerator(catalog, 127L, 0.0)
                        .newWorkloadSequence();

        List<CacheOperation<String, Product>> firstScan =
                sequence.sequentialScan(catalog.size());

        List<CacheOperation<String, Product>> secondScan =
                sequence.sequentialScan(catalog.size());

        assertTrue(firstScan.stream().allMatch(
                operation -> operation.type() == CacheOperation.Type.PUT));

        assertTrue(secondScan.stream().allMatch(
                operation -> operation.type() == CacheOperation.Type.GET));
    }

    @Test
    void continuousChangingWorkloadRetainsItsPhaseOrder() {

        ProductCatalog catalog = ProductCatalog.standard();

        ProductWorkloadGenerator.WorkloadSequence sequence =
                new ProductWorkloadGenerator(catalog, 129L, 0.0)
                        .newWorkloadSequence();

        List<CacheOperation<String, Product>> operations =
                sequence.changingWorkload(90, 1, 1.0);

        String hotProductId = catalog.getProducts().get(0).id();

        for (int i = 30; i < 60; i++) {
            assertEquals(hotProductId, operations.get(i).key());
        }

        for (int i = 60; i < 90; i++) {
            String expectedId = catalog.getProducts()
                    .get((i - 60) % catalog.size())
                    .id();

            assertEquals(expectedId, operations.get(i).key());
        }
    }

    @Test
    void uniformAccessUsesOnlyProductsFromTheCatalogue() {

        ProductCatalog catalog = ProductCatalog.standard();

        ProductWorkloadGenerator generator =
                new ProductWorkloadGenerator(catalog, 10L);

        List<CacheOperation<String, Product>> operations =
                generator.uniformAccess(200);

        Set<String> catalogueIds = new HashSet<>();

        for (Product product : catalog.getProducts()) {
            catalogueIds.add(product.id());
        }

        assertEquals(200, operations.size());

        for (CacheOperation<String, Product> operation : operations) {
            assertTrue(catalogueIds.contains(operation.key()));

            if (operation.type() == CacheOperation.Type.PUT) {
                assertEquals(operation.key(), operation.value().id());
            }
        }
    }

    @Test
    void repeatedHotSetUsesOnlyConfiguredHotProducts() {

        ProductCatalog catalog = ProductCatalog.standard();

        ProductWorkloadGenerator generator =
                new ProductWorkloadGenerator(catalog, 20L);

        List<CacheOperation<String, Product>> operations =
                generator.repeatedHotSet(500, 3);

        Set<String> hotProductIds = new HashSet<>();

        for (int i = 0; i < 3; i++) {
            hotProductIds.add(catalog.getProducts().get(i).id());
        }

        assertTrue(operations.stream()
                .allMatch(operation -> hotProductIds.contains(operation.key())));
    }

    @Test
    void highlySkewedWorkloadFavorsConfiguredHotSet() {

        ProductCatalog catalog = ProductCatalog.standard();

        ProductWorkloadGenerator generator =
                new ProductWorkloadGenerator(catalog, 30L);

        List<CacheOperation<String, Product>> operations =
                generator.highlySkewed(10_000, 2, 0.90);

        Set<String> hotProductIds = Set.of(
                catalog.getProducts().get(0).id(),
                catalog.getProducts().get(1).id());

        long hotAccesses = operations.stream()
                .filter(operation -> hotProductIds.contains(operation.key()))
                .count();

        assertTrue(hotAccesses > 8_500);
        assertTrue(hotAccesses < 9_500);
    }

    @Test
    void sequentialScanFollowsCatalogueOrder() {

        ProductCatalog catalog = ProductCatalog.standard();

        ProductWorkloadGenerator generator =
                new ProductWorkloadGenerator(catalog, 40L);

        List<CacheOperation<String, Product>> operations =
                generator.sequentialScan(catalog.size() + 3);

        for (int i = 0; i < operations.size(); i++) {
            String expectedId = catalog.getProducts()
                    .get(i % catalog.size())
                    .id();

            assertEquals(expectedId, operations.get(i).key());
        }

        assertEquals(CacheOperation.Type.PUT, operations.get(0).type());
    }

    @Test
    void changingWorkloadContainsSkewedAndSequentialPhases() {

        ProductCatalog catalog = ProductCatalog.standard();

        ProductWorkloadGenerator generator =
                new ProductWorkloadGenerator(catalog, 50L);

        List<CacheOperation<String, Product>> operations =
                generator.changingWorkload(90, 1, 1.0);

        assertEquals(90, operations.size());

        String hotProductId = catalog.getProducts().get(0).id();

        for (int i = 30; i < 60; i++) {
            assertEquals(hotProductId, operations.get(i).key());
        }

        for (int i = 60; i < 90; i++) {
            String expectedId = catalog.getProducts()
                    .get((i - 60) % catalog.size())
                    .id();

            assertEquals(expectedId, operations.get(i).key());
        }
    }

    @Test
    void firstUseIsPutAndLaterUsesAreGetAcrossWorkloadPhases() {

        ProductWorkloadGenerator generator =
                new ProductWorkloadGenerator(
                        ProductCatalog.standard(),
                        60L);

        List<CacheOperation<String, Product>> allOperations =
                new ArrayList<>();

        allOperations.addAll(generator.uniformAccess(80));
        allOperations.addAll(generator.repeatedHotSet(50, 3));
        allOperations.addAll(generator.highlySkewed(50, 3, 0.80));
        allOperations.addAll(generator.sequentialScan(40));

        Set<String> initializedProductIds = new HashSet<>();

        for (CacheOperation<String, Product> operation : allOperations) {

            boolean firstUse =
                    initializedProductIds.add(operation.key());

            if (firstUse) {
                assertEquals(CacheOperation.Type.PUT, operation.type());
            }

            if (operation.type() == CacheOperation.Type.PUT) {
                assertEquals(operation.key(), operation.value().id());
            }
        }
    }

    @Test
    void canGenerateExplicitPutUpdatesForPreviouslySeenProducts() {

        ProductWorkloadGenerator generator =
                new ProductWorkloadGenerator(
                        ProductCatalog.standard(),
                        55L,
                        1.0);

        List<CacheOperation<String, Product>> operations =
                generator.uniformAccess(100);

        assertTrue(operations.stream()
                .allMatch(operation -> operation.type() == CacheOperation.Type.PUT));

        long distinctProducts = operations.stream()
                .map(CacheOperation::key)
                .distinct()
                .count();

        assertTrue(distinctProducts < operations.size());
    }

    @Test
    void generatedTracesAreImmutable() {

        ProductWorkloadGenerator generator =
                new ProductWorkloadGenerator(
                        ProductCatalog.standard(),
                        70L);

        List<CacheOperation<String, Product>> operations =
                generator.uniformAccess(10);

        assertThrows(
                UnsupportedOperationException.class,
                () -> operations.add(
                        CacheOperation.get("P001")));
    }

    @Test
    void rejectsInvalidWorkloadConfiguration() {

        ProductCatalog catalog = ProductCatalog.standard();

        ProductWorkloadGenerator generator =
                new ProductWorkloadGenerator(catalog, 80L);

        assertThrows(
                IllegalArgumentException.class,
                () -> generator.uniformAccess(-1));

        assertThrows(
                IllegalArgumentException.class,
                () -> generator.repeatedHotSet(10, 0));

        assertThrows(
                IllegalArgumentException.class,
                () -> generator.repeatedHotSet(10, catalog.size()));

        assertThrows(
                IllegalArgumentException.class,
                () -> generator.highlySkewed(10, 2, Double.NaN));

        assertThrows(
                IllegalArgumentException.class,
                () -> generator.highlySkewed(10, 2, 1.1));

        assertThrows(
                IllegalArgumentException.class,
                () -> generator.changingWorkload(10, 2, -0.1));

        assertThrows(
                IllegalArgumentException.class,
                () -> new ProductWorkloadGenerator(catalog, 81L, 1.1));
    }

    @Test
    void rejectsNullCatalogue() {

        assertThrows(
                NullPointerException.class,
                () -> new ProductWorkloadGenerator(null, 90L));
    }
}
