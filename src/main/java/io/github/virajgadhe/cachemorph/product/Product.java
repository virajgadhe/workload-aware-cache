package io.github.virajgadhe.cachemorph.product;

import java.math.BigDecimal;
import java.util.Objects;

public record Product(
        String id,
        String name,
        String category,
        BigDecimal price) {

    public Product {
        requireText(id, "Product ID");
        requireText(name, "Product name");
        requireText(category, "Product category");

        Objects.requireNonNull(price, "Product price cannot be null");

        if (price.signum() < 0) {
            throw new IllegalArgumentException(
                    "Product price cannot be negative");
        }
    }

    private static void requireText(String value, String fieldName) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(
                    fieldName + " cannot be blank");
        }
    }
}
