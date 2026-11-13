package io.github.virajgadhe.cachemorph.product;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ProductTest {

    @Test
    void createsProductWithExpectedValues() {

        Product product = new Product(
                "P001",
                "AeroBook 14",
                "Laptops",
                new BigDecimal("72999.00"));

        assertEquals("P001", product.id());
        assertEquals("AeroBook 14", product.name());
        assertEquals("Laptops", product.category());
        assertEquals(0, new BigDecimal("72999.00").compareTo(product.price()));
    }

    @Test
    void rejectsBlankProductFields() {

        assertThrows(
                IllegalArgumentException.class,
                () -> new Product(
                        " ",
                        "AeroBook 14",
                        "Laptops",
                        new BigDecimal("72999.00")));

        assertThrows(
                IllegalArgumentException.class,
                () -> new Product(
                        "P001",
                        "",
                        "Laptops",
                        new BigDecimal("72999.00")));

        assertThrows(
                IllegalArgumentException.class,
                () -> new Product(
                        "P001",
                        "AeroBook 14",
                        " ",
                        new BigDecimal("72999.00")));
    }

    @Test
    void rejectsNullPrice() {

        assertThrows(
                NullPointerException.class,
                () -> new Product("P001", "AeroBook 14", "Laptops", null));
    }

    @Test
    void rejectsNegativePrice() {

        assertThrows(
                IllegalArgumentException.class,
                () -> new Product(
                        "P001",
                        "AeroBook 14",
                        "Laptops",
                        new BigDecimal("-1.00")));
    }
}
