package io.github.virajgadhe.cachemorph.cache;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LruCacheTest {

    @Test
    void putAndGetReturnsStoredValue() {

        LruCache<String, Integer> cache = new LruCache<>(3);

        cache.put("A", 10);
        cache.put("B", 20);

        assertEquals(10, cache.get("A").orElseThrow());
        assertEquals(20, cache.get("B").orElseThrow());
    }

    @Test
    void getReturnsEmptyForMissingKey() {

        LruCache<String, Integer> cache = new LruCache<>(3);

        assertTrue(cache.get("A").isEmpty());
    }

    @Test
    void evictsLeastRecentlyUsedEntry() {

        LruCache<String, Integer> cache = new LruCache<>(3);

        cache.put("A", 10);
        cache.put("B", 20);
        cache.put("C", 30);

        cache.get("A");

        cache.put("D", 40);

        assertFalse(cache.containsKey("B"));
        assertTrue(cache.containsKey("A"));
        assertTrue(cache.containsKey("C"));
        assertTrue(cache.containsKey("D"));
    }

    @Test
    void getUpdatesRecency() {

        LruCache<String, Integer> cache = new LruCache<>(2);

        cache.put("A", 10);
        cache.put("B", 20);

        cache.get("A");
        cache.put("C", 30);

        assertFalse(cache.containsKey("B"));
        assertTrue(cache.containsKey("A"));
        assertTrue(cache.containsKey("C"));
    }

    @Test
    void updatingExistingKeyChangesItsRecency() {

        LruCache<String, Integer> cache = new LruCache<>(2);

        cache.put("A", 10);
        cache.put("B", 20);

        cache.put("A", 100);
        cache.put("C", 30);

        assertFalse(cache.containsKey("B"));
        assertTrue(cache.containsKey("A"));
        assertTrue(cache.containsKey("C"));

        assertEquals(100, cache.get("A").orElseThrow());
        assertEquals(30, cache.get("C").orElseThrow());
    }

    @Test
    void updatingExistingKeyDoesNotIncreaseSize() {

        LruCache<String, Integer> cache = new LruCache<>(3);

        cache.put("A", 10);
        cache.put("A", 100);

        assertEquals(100, cache.get("A").orElseThrow());
        assertEquals(1, cache.size());
    }

    @Test
    void containsKeyDoesNotChangeRecency() {

        LruCache<String, Integer> cache = new LruCache<>(2);

        cache.put("A", 10);
        cache.put("B", 20);

        cache.containsKey("A");
        cache.put("C", 30);

        assertFalse(cache.containsKey("A"));
        assertTrue(cache.containsKey("B"));
        assertTrue(cache.containsKey("C"));
    }

    @Test
    void repeatedAccessMaintainsCorrectRecencyOrder() {

        LruCache<String, Integer> cache = new LruCache<>(3);

        cache.put("A", 10);
        cache.put("B", 20);
        cache.put("C", 30);

        cache.get("A");
        cache.get("B");
        cache.get("A");

        cache.put("D", 40);

        assertFalse(cache.containsKey("C"));
        assertTrue(cache.containsKey("A"));
        assertTrue(cache.containsKey("B"));
        assertTrue(cache.containsKey("D"));
    }

    @Test
    void accessingMostRecentlyUsedEntryKeepsListValid() {

        LruCache<String, Integer> cache = new LruCache<>(3);

        cache.put("A", 10);
        cache.put("B", 20);
        cache.put("C", 30);

        cache.get("C");

        cache.put("D", 40);

        assertFalse(cache.containsKey("A"));
        assertTrue(cache.containsKey("B"));
        assertTrue(cache.containsKey("C"));
        assertTrue(cache.containsKey("D"));
    }

    @Test
    void missingKeyAccessDoesNotChangeRecency() {

        LruCache<String, Integer> cache = new LruCache<>(2);

        cache.put("A", 10);
        cache.put("B", 20);

        cache.get("X");

        cache.put("C", 30);

        assertFalse(cache.containsKey("A"));
        assertTrue(cache.containsKey("B"));
        assertTrue(cache.containsKey("C"));
    }

    @Test
    void cacheNeverExceedsConfiguredCapacity() {

        LruCache<String, Integer> cache = new LruCache<>(2);

        cache.put("A", 10);
        cache.put("B", 20);
        cache.put("C", 30);
        cache.put("D", 40);

        assertEquals(2, cache.size());
        assertEquals(2, cache.capacity());
    }

    @Test
    void capacityOneEvictsPreviousEntry() {

        LruCache<String, Integer> cache = new LruCache<>(1);

        cache.put("A", 10);
        cache.put("B", 20);

        assertFalse(cache.containsKey("A"));
        assertEquals(20, cache.get("B").orElseThrow());
    }

    @Test
    void constructorRejectsInvalidCapacity() {

        assertThrows(
                IllegalArgumentException.class,
                () -> new LruCache<String, Integer>(0)
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> new LruCache<String, Integer>(-1)
        );
    }

    @Test
    void putRejectsNullKeyAndValue() {

        LruCache<String, Integer> cache = new LruCache<>(3);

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

        LruCache<String, Integer> cache = new LruCache<>(3);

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
