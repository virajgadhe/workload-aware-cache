package io.github.virajgadhe.cachemorph.cache;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class LfuPolicyTest {

    @Test
    void emptyPolicyReturnsNoVictim() {

        LfuPolicy<String, Integer> policy = new LfuPolicy<>();

        assertTrue(policy.selectVictim().isEmpty());
    }

    @Test
    void selectsEntryWithLowestFrequency() {

        LfuPolicy<String, Integer> policy = new LfuPolicy<>();

        CacheEntry<String, Integer> a =
                createEntry("A", 10, 1, 5, 3);

        CacheEntry<String, Integer> b =
                createEntry("B", 20, 2, 6, 1);

        CacheEntry<String, Integer> c =
                createEntry("C", 30, 3, 7, 2);

        policy.onInsert(a);
        policy.onInsert(b);
        policy.onInsert(c);

        assertSame(b, policy.selectVictim().orElseThrow());
    }

    @Test
    void usesLruToBreakFrequencyTies() {

        LfuPolicy<String, Integer> policy = new LfuPolicy<>();

        CacheEntry<String, Integer> a =
                createEntry("A", 10, 1, 3, 2);

        CacheEntry<String, Integer> b =
                createEntry("B", 20, 2, 4, 2);

        policy.rebuild(List.of(b, a));

        assertSame(a, policy.selectVictim().orElseThrow());
    }

    @Test
    void accessingEntryMovesItToUpdatedFrequencyBucket() {

        LfuPolicy<String, Integer> policy = new LfuPolicy<>();

        CacheEntry<String, Integer> a =
                createEntry("A", 10, 1, 1, 1);

        CacheEntry<String, Integer> b =
                createEntry("B", 20, 2, 2, 1);

        policy.onInsert(a);
        policy.onInsert(b);

        // Simulate CacheEngine updating entry metadata.
        a.recordAccess(3);
        policy.onAccess(a);

        assertSame(b, policy.selectVictim().orElseThrow());
    }

    @Test
    void repeatedAccessUpdatesEntryFrequencyCorrectly() {

        LfuPolicy<String, Integer> policy = new LfuPolicy<>();

        CacheEntry<String, Integer> a =
                createEntry("A", 10, 1, 1, 1);

        CacheEntry<String, Integer> b =
                createEntry("B", 20, 2, 2, 1);

        policy.onInsert(a);
        policy.onInsert(b);

        a.recordAccess(3);
        policy.onAccess(a);

        a.recordAccess(4);
        policy.onAccess(a);

        assertSame(b, policy.selectVictim().orElseThrow());

        policy.onRemove(b);

        assertSame(a, policy.selectVictim().orElseThrow());
    }

    @Test
    void leastRecentlyUsedEntryWithinUpdatedFrequencyIsSelected() {

        LfuPolicy<String, Integer> policy = new LfuPolicy<>();

        CacheEntry<String, Integer> a =
                createEntry("A", 10, 1, 1, 1);

        CacheEntry<String, Integer> b =
                createEntry("B", 20, 2, 2, 1);

        policy.onInsert(a);
        policy.onInsert(b);

        // Both entries move to frequency 2.
        b.recordAccess(3);
        policy.onAccess(b);

        a.recordAccess(4);
        policy.onAccess(a);

        // B was accessed before A.
        assertSame(b, policy.selectVictim().orElseThrow());
    }

    @Test
    void removingEntryUpdatesFrequencyBucket() {

        LfuPolicy<String, Integer> policy = new LfuPolicy<>();

        CacheEntry<String, Integer> a =
                createEntry("A", 10, 1, 1, 1);

        CacheEntry<String, Integer> b =
                createEntry("B", 20, 2, 2, 2);

        policy.onInsert(a);
        policy.onInsert(b);

        policy.onRemove(a);

        assertSame(b, policy.selectVictim().orElseThrow());
    }

    @Test
    void removingLastEntryFromBucketDeletesBucket() {

        LfuPolicy<String, Integer> policy = new LfuPolicy<>();

        CacheEntry<String, Integer> a =
                createEntry("A", 10, 1, 1, 1);

        CacheEntry<String, Integer> b =
                createEntry("B", 20, 2, 2, 2);

        policy.onInsert(a);
        policy.onInsert(b);

        policy.onRemove(a);

        assertSame(b, policy.selectVictim().orElseThrow());

        policy.onRemove(b);

        assertTrue(policy.selectVictim().isEmpty());
    }

    @Test
    void rejectsDuplicateKeys() {

        LfuPolicy<String, Integer> policy = new LfuPolicy<>();

        CacheEntry<String, Integer> first =
                createEntry("A", 10, 1, 1, 1);

        CacheEntry<String, Integer> second =
                createEntry("A", 20, 2, 2, 1);

        policy.onInsert(first);

        assertThrows(
                IllegalArgumentException.class,
                () -> policy.onInsert(second)
        );

        assertSame(first, policy.selectVictim().orElseThrow());
    }

    @Test
    void rejectsAccessToUnregisteredEntry() {

        LfuPolicy<String, Integer> policy = new LfuPolicy<>();

        CacheEntry<String, Integer> unknown =
                createEntry("A", 10, 1, 1, 1);

        assertThrows(
                IllegalStateException.class,
                () -> policy.onAccess(unknown)
        );
    }

    @Test
    void rejectsAccessWhenFrequencyHasNotIncreased() {

        LfuPolicy<String, Integer> policy = new LfuPolicy<>();

        CacheEntry<String, Integer> a =
                createEntry("A", 10, 1, 1, 1);

        policy.onInsert(a);

        assertThrows(
                IllegalStateException.class,
                () -> policy.onAccess(a)
        );
    }

    @Test
    void rejectsDifferentEntryInstanceWithSameKey() {

        LfuPolicy<String, Integer> policy = new LfuPolicy<>();

        CacheEntry<String, Integer> registered =
                createEntry("A", 10, 1, 1, 1);

        CacheEntry<String, Integer> different =
                createEntry("A", 20, 2, 2, 2);

        policy.onInsert(registered);

        assertThrows(
                IllegalStateException.class,
                () -> policy.onAccess(different)
        );
    }

    @Test
    void rejectsRemovalOfUnregisteredEntry() {

        LfuPolicy<String, Integer> policy = new LfuPolicy<>();

        CacheEntry<String, Integer> unknown =
                createEntry("A", 10, 1, 1, 1);

        assertThrows(
                IllegalStateException.class,
                () -> policy.onRemove(unknown)
        );
    }

    @Test
    void rebuildRestoresFrequencyAndRecencyOrder() {

        LfuPolicy<String, Integer> policy = new LfuPolicy<>();

        CacheEntry<String, Integer> a =
                createEntry("A", 10, 1, 5, 2);

        CacheEntry<String, Integer> b =
                createEntry("B", 20, 2, 8, 2);

        CacheEntry<String, Integer> c =
                createEntry("C", 30, 3, 3, 1);

        policy.rebuild(List.of(b, c, a));

        assertSame(c, policy.selectVictim().orElseThrow());

        policy.onRemove(c);

        assertSame(a, policy.selectVictim().orElseThrow());
    }

    @Test
    void rebuildingWithEmptyCollectionClearsPolicy() {

        LfuPolicy<String, Integer> policy = new LfuPolicy<>();

        policy.onInsert(createEntry("A", 10, 1, 1, 1));

        policy.rebuild(List.of());

        assertTrue(policy.selectVictim().isEmpty());
    }

    @Test
    void failedRebuildPreservesExistingPolicyState() {

        LfuPolicy<String, Integer> policy = new LfuPolicy<>();

        CacheEntry<String, Integer> existing =
                createEntry("A", 10, 1, 1, 1);

        CacheEntry<String, Integer> first =
                createEntry("B", 20, 2, 2, 1);

        CacheEntry<String, Integer> duplicate =
                createEntry("B", 30, 3, 3, 2);

        policy.onInsert(existing);

        assertThrows(
                IllegalArgumentException.class,
                () -> policy.rebuild(List.of(first, duplicate))
        );

        assertSame(existing, policy.selectVictim().orElseThrow());
    }

    @Test
    void rejectsNullInputs() {

        LfuPolicy<String, Integer> policy = new LfuPolicy<>();

        assertThrows(
                NullPointerException.class,
                () -> policy.onInsert(null)
        );

        assertThrows(
                NullPointerException.class,
                () -> policy.onAccess(null)
        );

        assertThrows(
                NullPointerException.class,
                () -> policy.onRemove(null)
        );

        assertThrows(
                NullPointerException.class,
                () -> policy.rebuild(null)
        );
    }

    private CacheEntry<String, Integer> createEntry(
            String key,
            Integer value,
            long insertionOrder,
            long lastAccessOrder,
            long accessCount
    ) {
        return new CacheEntry<>(
                key,
                value,
                insertionOrder,
                lastAccessOrder,
                accessCount
        );
    }
}
