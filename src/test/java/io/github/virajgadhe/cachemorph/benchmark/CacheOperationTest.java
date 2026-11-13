package io.github.virajgadhe.cachemorph.benchmark;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CacheOperationTest {

    @Test
    void createsGetOperation() {
        CacheOperation<String, Integer> operation = CacheOperation.get("A");

        assertEquals(CacheOperation.Type.GET, operation.type());
        assertEquals("A", operation.key());
        assertNull(operation.value());
    }

    @Test
    void createsPutOperation() {
        CacheOperation<String, Integer> operation = CacheOperation.put("A", 10);

        assertEquals(CacheOperation.Type.PUT, operation.type());
        assertEquals("A", operation.key());
        assertEquals(10, operation.value());
    }

    @Test
    void rejectsNullType() {
        assertThrows(
                NullPointerException.class,
                () -> new CacheOperation<>(null, "A", null));
    }

    @Test
    void rejectsNullKey() {
        assertThrows(
                NullPointerException.class,
                () -> CacheOperation.get(null));
    }

    @Test
    void rejectsNullPutValue() {
        assertThrows(
                NullPointerException.class,
                () -> CacheOperation.put("A", null));
    }

    @Test
    void rejectsValueInGetOperation() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new CacheOperation<>(
                        CacheOperation.Type.GET, "A", 10));
    }
}
