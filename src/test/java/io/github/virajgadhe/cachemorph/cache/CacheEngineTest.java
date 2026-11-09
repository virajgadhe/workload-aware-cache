package io.github.virajgadhe.cachemorph.cache;

import org.junit.jupiter.api.Test;

import java.util.Collection;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class CacheEngineTest {

    @Test
    void putAndGetWorksWithFifoPolicy() {
        CacheEngine<String, Integer> cache =
                new CacheEngine<>(3, new FifoPolicy<>());

        cache.put("A", 10);
        cache.put("B", 20);

        assertEquals(10, cache.get("A").orElseThrow());
        assertEquals(20, cache.get("B").orElseThrow());
    }

    @Test
    void fifoPolicyEvictsOldestEntry() {
        CacheEngine<String, Integer> cache =
                new CacheEngine<>(2, new FifoPolicy<>());

        cache.put("A", 10);
        cache.put("B", 20);
        cache.put("C", 30);

        assertFalse(cache.containsKey("A"));
        assertTrue(cache.containsKey("B"));
        assertTrue(cache.containsKey("C"));
    }

    @Test
    void fifoAccessDoesNotChangeInsertionOrder() {
        CacheEngine<String, Integer> cache =
                new CacheEngine<>(2, new FifoPolicy<>());

        cache.put("A", 10);
        cache.put("B", 20);

        cache.get("B");
        cache.put("C", 30);

        assertFalse(cache.containsKey("A"));
        assertTrue(cache.containsKey("B"));
        assertTrue(cache.containsKey("C"));
    }

    @Test
    void lruPolicyEvictsLeastRecentlyUsedEntry() {
        CacheEngine<String, Integer> cache =
                new CacheEngine<>(2, new LruPolicy<>());

        cache.put("A", 10);
        cache.put("B", 20);

        cache.get("A");
        cache.put("C", 30);

        assertFalse(cache.containsKey("B"));
        assertTrue(cache.containsKey("A"));
        assertTrue(cache.containsKey("C"));
    }

    @Test
    void updatingExistingEntryMakesItMostRecentlyUsed() {
        CacheEngine<String, Integer> cache =
                new CacheEngine<>(2, new LruPolicy<>());

        cache.put("A", 10);
        cache.put("B", 20);

        cache.put("A", 100);
        cache.put("C", 30);

        assertFalse(cache.containsKey("B"));
        assertTrue(cache.containsKey("A"));
        assertTrue(cache.containsKey("C"));

        assertEquals(100, cache.get("A").orElseThrow());
    }

    @Test
    void containsKeyDoesNotChangeLruOrder() {
        CacheEngine<String, Integer> cache =
                new CacheEngine<>(2, new LruPolicy<>());

        cache.put("A", 10);
        cache.put("B", 20);

        assertTrue(cache.containsKey("A"));

        cache.put("C", 30);

        assertFalse(cache.containsKey("A"));
        assertTrue(cache.containsKey("B"));
        assertTrue(cache.containsKey("C"));
    }

    @Test
    void getTracksCacheHits() {
        CacheEngine<String, Integer> cache =
                new CacheEngine<>(3, new FifoPolicy<>());

        cache.put("A", 10);
        cache.get("A");

        assertEquals(1, cache.getHitCount());
        assertEquals(0, cache.getMissCount());
    }

    @Test
    void getTracksCacheMisses() {
        CacheEngine<String, Integer> cache =
                new CacheEngine<>(3, new FifoPolicy<>());

        cache.get("A");

        assertEquals(0, cache.getHitCount());
        assertEquals(1, cache.getMissCount());
    }

    @Test
    void calculatesHitRatioCorrectly() {
        CacheEngine<String, Integer> cache =
                new CacheEngine<>(3, new FifoPolicy<>());

        cache.put("A", 10);

        cache.get("A");
        cache.get("B");
        cache.get("A");
        cache.get("C");

        assertEquals(0.5, cache.getHitRatio(), 0.0001);
    }

    @Test
    void hitRatioIsZeroWhenNoRequestsHaveBeenMade() {
        CacheEngine<String, Integer> cache =
                new CacheEngine<>(3, new FifoPolicy<>());

        assertEquals(0.0, cache.getHitRatio());
    }

    @Test
    void updatingExistingKeyDoesNotIncreaseCacheSize() {
        CacheEngine<String, Integer> cache =
                new CacheEngine<>(2, new FifoPolicy<>());

        cache.put("A", 10);
        cache.put("A", 100);

        assertEquals(1, cache.size());
        assertEquals(100, cache.get("A").orElseThrow());
    }

    @Test
    void evictionCountTracksActualEvictions() {
        CacheEngine<String, Integer> cache =
                new CacheEngine<>(2, new FifoPolicy<>());

        cache.put("A", 10);
        cache.put("B", 20);

        assertEquals(0, cache.getEvictionCount());

        cache.put("C", 30);

        assertEquals(1, cache.getEvictionCount());

        // Updating an existing entry is not an eviction.
        cache.put("C", 300);

        assertEquals(1, cache.getEvictionCount());

        cache.put("D", 40);

        assertEquals(2, cache.getEvictionCount());
    }

    @Test
    void switchingFromFifoToLruPreservesCacheEntries() {
        CacheEngine<String, Integer> cache =
                new CacheEngine<>(3, new FifoPolicy<>());

        cache.put("A", 10);
        cache.put("B", 20);
        cache.put("C", 30);

        cache.get("A");

        cache.switchPolicy(new LruPolicy<>());

        assertTrue(cache.containsKey("A"));
        assertTrue(cache.containsKey("B"));
        assertTrue(cache.containsKey("C"));

        cache.put("D", 40);

        assertFalse(cache.containsKey("B"));
        assertTrue(cache.containsKey("A"));
        assertTrue(cache.containsKey("C"));
        assertTrue(cache.containsKey("D"));
    }

    @Test
    void switchingFromLruToFifoPreservesInsertionOrder() {
        CacheEngine<String, Integer> cache =
                new CacheEngine<>(3, new LruPolicy<>());

        cache.put("A", 10);
        cache.put("B", 20);
        cache.put("C", 30);

        cache.get("A");

        cache.switchPolicy(new FifoPolicy<>());

        cache.put("D", 40);

        assertFalse(cache.containsKey("A"));
        assertTrue(cache.containsKey("B"));
        assertTrue(cache.containsKey("C"));
        assertTrue(cache.containsKey("D"));
    }

    @Test
    void switchingPolicyPreservesPerformanceCounters() {
        CacheEngine<String, Integer> cache =
                new CacheEngine<>(3, new FifoPolicy<>());

        cache.put("A", 10);

        cache.get("A");
        cache.get("B");

        cache.switchPolicy(new LruPolicy<>());

        assertEquals(1, cache.getHitCount());
        assertEquals(1, cache.getMissCount());
        assertEquals(0.5, cache.getHitRatio(), 0.0001);
    }

    @Test
    void constructorResetsProvidedPolicyState() {
        FifoPolicy<String, Integer> policy = new FifoPolicy<>();

        CacheEntry<String, Integer> staleEntry =
                new CacheEntry<>("STALE", -1, 1, 1, 1);

        policy.onInsert(staleEntry);

        CacheEngine<String, Integer> cache =
                new CacheEngine<>(2, policy);

        cache.put("A", 10);
        cache.put("B", 20);
        cache.put("C", 30);

        assertFalse(cache.containsKey("A"));
        assertTrue(cache.containsKey("B"));
        assertTrue(cache.containsKey("C"));
    }

    @Test
    void failedPolicyRebuildKeepsCurrentPolicyActive() {
        CacheEngine<String, Integer> cache =
                new CacheEngine<>(2, new FifoPolicy<>());

        cache.put("A", 10);
        cache.put("B", 20);

        assertThrows(
                IllegalStateException.class,
                () -> cache.switchPolicy(new FailingRebuildPolicy<>())
        );

        // The original FIFO policy should still be active.
        cache.put("C", 30);

        assertFalse(cache.containsKey("A"));
        assertTrue(cache.containsKey("B"));
        assertTrue(cache.containsKey("C"));
    }

    @Test
    void constructorRejectsInvalidCapacity() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new CacheEngine<String, Integer>(
                        0, new FifoPolicy<>()
                )
        );
    }

    @Test
    void constructorRejectsNullPolicy() {
        assertThrows(
                NullPointerException.class,
                () -> new CacheEngine<String, Integer>(3, null)
        );
    }

    @Test
    void putRejectsNullKeyAndValue() {
        CacheEngine<String, Integer> cache =
                new CacheEngine<>(3, new FifoPolicy<>());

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
    void getRejectsNullKey() {
        CacheEngine<String, Integer> cache =
                new CacheEngine<>(3, new FifoPolicy<>());

        assertThrows(
                NullPointerException.class,
                () -> cache.get(null)
        );
    }

    @Test
    void switchingPolicyRejectsNull() {
        CacheEngine<String, Integer> cache =
                new CacheEngine<>(3, new FifoPolicy<>());

        assertThrows(
                NullPointerException.class,
                () -> cache.switchPolicy(null)
        );
    }

    @Test
    void getReturnsEmptyForMissingKey() {
        CacheEngine<String, Integer> cache =
                new CacheEngine<>(3, new FifoPolicy<>());

        assertTrue(cache.get("A").isEmpty());
    }

    @Test
    void fifoUpdatingExistingKeyPreservesInsertionOrder() {
        CacheEngine<String, Integer> cache =
                new CacheEngine<>(2, new FifoPolicy<>());

        cache.put("A", 10);
        cache.put("B", 20);

        cache.put("A", 100);
        cache.put("C", 30);

        assertFalse(cache.containsKey("A"));
        assertTrue(cache.containsKey("B"));
        assertTrue(cache.containsKey("C"));
    }

    @Test
    void fifoRepeatedUpdatesDoNotCreateDuplicateEntries() {
        CacheEngine<String, Integer> cache =
                new CacheEngine<>(2, new FifoPolicy<>());

        cache.put("A", 10);
        cache.put("B", 20);

        cache.put("A", 100);

        cache.put("C", 30);
        cache.put("D", 40);
        cache.put("E", 50);

        assertFalse(cache.containsKey("A"));
        assertFalse(cache.containsKey("B"));
        assertFalse(cache.containsKey("C"));

        assertTrue(cache.containsKey("D"));
        assertTrue(cache.containsKey("E"));

        assertEquals(2, cache.size());
    }

    @Test
    void lruPutAndGetReturnsStoredValues() {
        CacheEngine<String, Integer> cache =
                new CacheEngine<>(3, new LruPolicy<>());

        cache.put("A", 10);
        cache.put("B", 20);

        assertEquals(10, cache.get("A").orElseThrow());
        assertEquals(20, cache.get("B").orElseThrow());
    }

    @Test
    void lruRepeatedAccessMaintainsCorrectRecencyOrder() {
        CacheEngine<String, Integer> cache =
                new CacheEngine<>(3, new LruPolicy<>());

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
    void lruAccessingMostRecentlyUsedEntryKeepsListValid() {
        CacheEngine<String, Integer> cache =
                new CacheEngine<>(3, new LruPolicy<>());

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
    void lruMissingKeyAccessDoesNotChangeRecency() {
        CacheEngine<String, Integer> cache =
                new CacheEngine<>(2, new LruPolicy<>());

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
        CacheEngine<String, Integer> cache =
                new CacheEngine<>(2, new LruPolicy<>());

        cache.put("A", 10);
        cache.put("B", 20);
        cache.put("C", 30);
        cache.put("D", 40);

        assertEquals(2, cache.size());
        assertEquals(2, cache.capacity());
    }

    @Test
    void capacityOneEvictsPreviousEntry() {
        CacheEngine<String, Integer> fifoCache =
                new CacheEngine<>(1, new FifoPolicy<>());

        fifoCache.put("A", 10);
        fifoCache.put("B", 20);

        assertFalse(fifoCache.containsKey("A"));
        assertTrue(fifoCache.containsKey("B"));

        CacheEngine<String, Integer> lruCache =
                new CacheEngine<>(1, new LruPolicy<>());

        lruCache.put("A", 10);
        lruCache.put("B", 20);

        assertFalse(lruCache.containsKey("A"));
        assertTrue(lruCache.containsKey("B"));
    }

    @Test
    void constructorRejectsNegativeCapacity() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new CacheEngine<String, Integer>(
                        -1, new FifoPolicy<>()
                )
        );
    }

    @Test
    void containsKeyRejectsNullKey() {
        CacheEngine<String, Integer> cache =
                new CacheEngine<>(3, new FifoPolicy<>());

        assertThrows(
                NullPointerException.class,
                () -> cache.containsKey(null)
        );
    }

    @Test
void lfuPolicyEvictsLeastFrequentlyUsedEntry() {

    CacheEngine<String, Integer> cache =
            new CacheEngine<>(3, new LfuPolicy<>());

    cache.put("A", 10);
    cache.put("B", 20);
    cache.put("C", 30);

    cache.get("A");
    cache.get("A");
    cache.get("B");

    cache.put("D", 40);

    assertTrue(cache.containsKey("A"));
    assertTrue(cache.containsKey("B"));
    assertFalse(cache.containsKey("C"));
    assertTrue(cache.containsKey("D"));
}

@Test
void lfuPolicyUsesLruToBreakFrequencyTies() {

    CacheEngine<String, Integer> cache =
            new CacheEngine<>(3, new LfuPolicy<>());

    cache.put("A", 10);
    cache.put("B", 20);
    cache.put("C", 30);

    cache.get("A");
    cache.get("B");
    cache.get("C");

    cache.put("D", 40);

    assertFalse(cache.containsKey("A"));
    assertTrue(cache.containsKey("B"));
    assertTrue(cache.containsKey("C"));
    assertTrue(cache.containsKey("D"));
}

@Test
void updatingExistingKeyIncreasesLfuFrequency() {

    CacheEngine<String, Integer> cache =
            new CacheEngine<>(2, new LfuPolicy<>());

    cache.put("A", 10);
    cache.put("B", 20);

    cache.put("A", 100);
    cache.put("C", 30);

    assertTrue(cache.containsKey("A"));
    assertFalse(cache.containsKey("B"));
    assertTrue(cache.containsKey("C"));

    assertEquals(100, cache.get("A").orElseThrow());
}

@Test
void switchingFromFifoToLfuPreservesAccessFrequency() {

    CacheEngine<String, Integer> cache =
            new CacheEngine<>(3, new FifoPolicy<>());

    cache.put("A", 10);
    cache.put("B", 20);
    cache.put("C", 30);

    cache.get("A");
    cache.get("A");
    cache.get("B");

    cache.switchPolicy(new LfuPolicy<>());

    cache.put("D", 40);

    assertTrue(cache.containsKey("A"));
    assertTrue(cache.containsKey("B"));
    assertFalse(cache.containsKey("C"));
    assertTrue(cache.containsKey("D"));
}

@Test
void switchingFromLfuToFifoRestoresInsertionOrder() {

    CacheEngine<String, Integer> cache =
            new CacheEngine<>(3, new LfuPolicy<>());

    cache.put("A", 10);
    cache.put("B", 20);
    cache.put("C", 30);

    cache.get("A");
    cache.get("A");

    cache.switchPolicy(new FifoPolicy<>());

    cache.put("D", 40);

    assertFalse(cache.containsKey("A"));
    assertTrue(cache.containsKey("B"));
    assertTrue(cache.containsKey("C"));
    assertTrue(cache.containsKey("D"));
}

    private static final class FailingRebuildPolicy<K, V>
            implements ReplacementPolicy<K, V> {

        @Override
        public void onInsert(CacheEntry<K, V> entry) {
        }

        @Override
        public void onAccess(CacheEntry<K, V> entry) {
        }

        @Override
        public void onRemove(CacheEntry<K, V> entry) {
        }

        @Override
        public Optional<CacheEntry<K, V>> selectVictim() {
            return Optional.empty();
        }

        @Override
        public void rebuild(Collection<CacheEntry<K, V>> entries) {
            throw new IllegalStateException("Simulated rebuild failure");
        }
    }
}
