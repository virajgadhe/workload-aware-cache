package io.github.virajgadhe.cachemorph.benchmark;

import java.util.Objects;

public record CacheOperation<K, V>(
        Type type,
        K key,
        V value) {

    public enum Type {
        GET,
        PUT
    }

    public CacheOperation {
        Objects.requireNonNull(type, "Operation type cannot be null");
        Objects.requireNonNull(key, "Key cannot be null");

        if (type == Type.PUT) {
            Objects.requireNonNull(value, "PUT value cannot be null");
        } else if (value != null) {
            throw new IllegalArgumentException(
                    "GET operation cannot include a value");
        }
    }

    public static <K, V> CacheOperation<K, V> get(K key) {
        return new CacheOperation<>(Type.GET, key, null);
    }

    public static <K, V> CacheOperation<K, V> put(K key, V value) {
        return new CacheOperation<>(Type.PUT, key, value);
    }
}
