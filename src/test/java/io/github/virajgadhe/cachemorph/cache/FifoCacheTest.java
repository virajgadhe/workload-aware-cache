package io.github.virajgadhe.cachemorph.cache;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class FifoCacheTest {

    @Test
    void putAndGetReturnsStoredValue() {

        FifoCache<String, Integer> cache = new FifoCache<>(3);

        cache.put("A", 10);
        cache.put("B", 20);

        assertEquals(10, cache.get("A").orElseThrow());
        assertEquals(20, cache.get("B").orElseThrow());
    }

    @Test
    void getReturnsEmptyForMissingKey() {

        FifoCache<String, Integer> cache = new FifoCache<>(3);

        assertTrue(cache.get("A").isEmpty());
    }

    @Test
    void evictsOldestEntryWhenCacheIsFull() {

        FifoCache<String, Integer> cache = new FifoCache<>(3);

        cache.put("A", 10);
        cache.put("B", 20);
        cache.put("C", 30);
        cache.put("D", 40);

        assertFalse(cache.containsKey("A"));
        assertTrue(cache.containsKey("B"));
        assertTrue(cache.containsKey("C"));
        assertTrue(cache.containsKey("D"));
    }

    @Test
    void getDoesNotChangeFifoInsertionOrder() {

        FifoCache<String, Integer> cache = new FifoCache<>(2);

        cache.put("A", 10);
        cache.put("B", 20);

        cache.get("A");

        cache.put("C", 30);

        assertFalse(cache.containsKey("A"));
        assertTrue(cache.containsKey("B"));
        assertTrue(cache.containsKey("C"));
    }

    @Test
    void updatingExistingKeyDoesNotChangeInsertionOrder() {

        FifoCache<String, Integer> cache = new FifoCache<>(2);

        cache.put("A", 10);
        cache.put("B", 20);

        cache.put("A", 100);
        cache.put("C", 30);

        assertFalse(cache.containsKey("A"));
        assertEquals(20, cache.get("B").orElseThrow());
        assertEquals(30, cache.get("C").orElseThrow());
    }

    @Test
    void updatingExistingKeyChangesItsValueWithoutIncreasingSize() {

        FifoCache<String, Integer> cache = new FifoCache<>(3);

        cache.put("A", 10);
        cache.put("A", 100);

        assertEquals(100, cache.get("A").orElseThrow());
        assertEquals(1, cache.size());
    }

    @Test
    void updatingExistingKeyDoesNotCreateDuplicateFifoEntries() {

        FifoCache<String, Integer> cache = new FifoCache<>(2);

        cache.put("A", 10);
        cache.put("B", 20);

        cache.put("A", 100);

        cache.put("C", 30);
        cache.put("D", 40);
        cache.put("E", 50);

        assertFalse(cache.containsKey("A"));
        assertFalse(cache.containsKey("B"));
        assertFalse(cache.containsKey("C"));

        assertEquals(40, cache.get("D").orElseThrow());
        assertEquals(50, cache.get("E").orElseThrow());

        assertEquals(2, cache.size());
    }

    @Test
    void cacheNeverExceedsConfiguredCapacity() {

        FifoCache<String, Integer> cache = new FifoCache<>(2);

        cache.put("A", 10);
        cache.put("B", 20);
        cache.put("C", 30);
        cache.put("D", 40);

        assertEquals(2, cache.size());
        assertEquals(2, cache.capacity());
    }

    @Test
    void capacityOneEvictsPreviousEntry() {

        FifoCache<String, Integer> cache = new FifoCache<>(1);

        cache.put("A", 10);
        cache.put("B", 20);

        assertFalse(cache.containsKey("A"));
        assertEquals(20, cache.get("B").orElseThrow());
    }

    @Test
    void constructorRejectsInvalidCapacity() {

        assertThrows(
                IllegalArgumentException.class,
                () -> new FifoCache<String, Integer>(0)
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> new FifoCache<String, Integer>(-1)
        );
    }

    @Test
    void putRejectsNullKeyAndValue() {

        FifoCache<String, Integer> cache = new FifoCache<>(3);

        assertThrows(
                NullPointerException.class,
                () -> cache.put(null, 10)
        );

        assertThrows(
                NullPointerException.class,
                () -> cache.put("A", null)
        );
    }

    @Test
    void getAndContainsKeyRejectNullKeys() {

        FifoCache<String, Integer> cache = new FifoCache<>(3);

        assertThrows(
                NullPointerException.class,
                () -> cache.get(null)
        );

        assertThrows(
                NullPointerException.class,
                () -> cache.containsKey(null)
        );
    }
}
