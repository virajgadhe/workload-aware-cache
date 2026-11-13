package io.github.virajgadhe.cachemorph.product;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProductCatalogTest {

    @Test
    void standardCatalogueContainsMoreProductsThanCacheCapacity() {

        ProductCatalog catalog = ProductCatalog.standard();

        assertTrue(catalog.size() > 16);
        assertEquals(32, catalog.size());
    }

    @Test
    void standardCatalogueContainsUniqueProductIds() {

        ProductCatalog catalog = ProductCatalog.standard();

        long uniqueIds = catalog.getProducts().stream()
                .map(Product::id)
                .distinct()
                .count();

        assertEquals(catalog.size(), uniqueIds);
    }

    @Test
    void findsProductsById() {

        ProductCatalog catalog = ProductCatalog.standard();

        Product product = catalog.findById("P001").orElseThrow();

        assertEquals("AeroBook 14", product.name());
        assertEquals("Laptops", product.category());
        assertEquals(
                0,
                new BigDecimal("72999.00").compareTo(product.price()));
    }

    @Test
    void returnsEmptyWhenProductDoesNotExist() {

        assertTrue(
                ProductCatalog.standard()
                        .findById("P999")
                        .isEmpty());
    }

    @Test
    void catalogueAndProductListAreImmutable() {

        ProductCatalog catalog = ProductCatalog.standard();

        assertThrows(
                UnsupportedOperationException.class,
                () -> catalog.getProducts().clear());
    }

    @Test
    void rejectsEmptyCatalogue() {

        assertThrows(
                IllegalArgumentException.class,
                () -> new ProductCatalog(List.of()));
    }

    @Test
    void rejectsNullCatalogue() {

        assertThrows(
                NullPointerException.class,
                () -> new ProductCatalog(null));
    }

    @Test
    void rejectsDuplicateProductIds() {

        Product first = new Product(
                "P001", "Product A", "Category A", new BigDecimal("100.00"));

        Product second = new Product(
                "P001", "Product B", "Category B", new BigDecimal("200.00"));

        assertThrows(
                IllegalArgumentException.class,
                () -> new ProductCatalog(List.of(first, second)));
    }

    @Test
    void standardCatalogueIsAvailableAndNonNull() {

        assertNotNull(ProductCatalog.standard());
    }
}
