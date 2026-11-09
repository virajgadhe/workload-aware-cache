package io.github.virajgadhe.cachemorph.cache;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class LruPolicyTest {

    @Test
    void emptyPolicyReturnsNoVictim() {

        LruPolicy<String, Integer> policy = new LruPolicy<>();

        assertTrue(policy.selectVictim().isEmpty());
    }

    @Test
    void selectsLeastRecentlyUsedEntry() {

        LruPolicy<String, Integer> policy = new LruPolicy<>();

        CacheEntry<String, Integer> a = createEntry("A", 10, 1);
        CacheEntry<String, Integer> b = createEntry("B", 20, 2);
        CacheEntry<String, Integer> c = createEntry("C", 30, 3);

        policy.onInsert(a);
        policy.onInsert(b);
        policy.onInsert(c);

        assertSame(a, policy.selectVictim().orElseThrow());
    }

    @Test
    void accessingEntryMovesItToMostRecentlyUsedPosition() {

        LruPolicy<String, Integer> policy = new LruPolicy<>();

        CacheEntry<String, Integer> a = createEntry("A", 10, 1);
        CacheEntry<String, Integer> b = createEntry("B", 20, 2);
        CacheEntry<String, Integer> c = createEntry("C", 30, 3);

        policy.onInsert(a);
        policy.onInsert(b);
        policy.onInsert(c);

        policy.onAccess(a);

        assertSame(b, policy.selectVictim().orElseThrow());
    }

    @Test
    void accessingMostRecentlyUsedEntryKeepsListValid() {

        LruPolicy<String, Integer> policy = new LruPolicy<>();

        CacheEntry<String, Integer> a = createEntry("A", 10, 1);
        CacheEntry<String, Integer> b = createEntry("B", 20, 2);
        CacheEntry<String, Integer> c = createEntry("C", 30, 3);

        policy.onInsert(a);
        policy.onInsert(b);
        policy.onInsert(c);

        policy.onAccess(c);

        assertSame(a, policy.selectVictim().orElseThrow());
    }

    @Test
    void repeatedAccessMaintainsCorrectOrder() {

        LruPolicy<String, Integer> policy = new LruPolicy<>();

        CacheEntry<String, Integer> a = createEntry("A", 10, 1);
        CacheEntry<String, Integer> b = createEntry("B", 20, 2);
        CacheEntry<String, Integer> c = createEntry("C", 30, 3);

        policy.onInsert(a);
        policy.onInsert(b);
        policy.onInsert(c);

        policy.onAccess(a);
        policy.onAccess(b);
        policy.onAccess(a);

        assertSame(c, policy.selectVictim().orElseThrow());
    }

    @Test
    void removesLeastRecentlyUsedEntry() {

        LruPolicy<String, Integer> policy = new LruPolicy<>();

        CacheEntry<String, Integer> a = createEntry("A", 10, 1);
        CacheEntry<String, Integer> b = createEntry("B", 20, 2);

        policy.onInsert(a);
        policy.onInsert(b);
        policy.onRemove(a);

        assertSame(b, policy.selectVictim().orElseThrow());
    }

    @Test
    void removesEntryThatIsNotLeastRecentlyUsed() {

        LruPolicy<String, Integer> policy = new LruPolicy<>();

        CacheEntry<String, Integer> a = createEntry("A", 10, 1);
        CacheEntry<String, Integer> b = createEntry("B", 20, 2);
        CacheEntry<String, Integer> c = createEntry("C", 30, 3);

        policy.onInsert(a);
        policy.onInsert(b);
        policy.onInsert(c);

        policy.onRemove(b);

        assertSame(a, policy.selectVictim().orElseThrow());
    }

    @Test
    void rejectsDuplicateKeys() {

        LruPolicy<String, Integer> policy = new LruPolicy<>();

        CacheEntry<String, Integer> first = createEntry("A", 10, 1);
        CacheEntry<String, Integer> second = createEntry("A", 20, 2);

        policy.onInsert(first);

        assertThrows(
                IllegalArgumentException.class,
                () -> policy.onInsert(second)
        );

        assertSame(first, policy.selectVictim().orElseThrow());
    }

    @Test
    void rejectsAccessToUnregisteredEntry() {

        LruPolicy<String, Integer> policy = new LruPolicy<>();

        CacheEntry<String, Integer> registered = createEntry("A", 10, 1);
        CacheEntry<String, Integer> unknown = createEntry("B", 20, 2);

        policy.onInsert(registered);

        assertThrows(
                IllegalStateException.class,
                () -> policy.onAccess(unknown)
        );

        assertSame(registered, policy.selectVictim().orElseThrow());
    }

    @Test
    void rejectsDifferentEntryInstanceWithSameKey() {

        LruPolicy<String, Integer> policy = new LruPolicy<>();

        CacheEntry<String, Integer> registered = createEntry("A", 10, 1);
        CacheEntry<String, Integer> different = createEntry("A", 20, 2);

        policy.onInsert(registered);

        assertThrows(
                IllegalStateException.class,
                () -> policy.onAccess(different)
        );
    }

    @Test
    void rejectsRemovalOfUnregisteredEntry() {

        LruPolicy<String, Integer> policy = new LruPolicy<>();

        CacheEntry<String, Integer> registered = createEntry("A", 10, 1);
        CacheEntry<String, Integer> unknown = createEntry("B", 20, 2);

        policy.onInsert(registered);

        assertThrows(
                IllegalStateException.class,
                () -> policy.onRemove(unknown)
        );

        assertSame(registered, policy.selectVictim().orElseThrow());
    }

    @Test
    void rebuildRestoresOrderUsingAccessHistory() {

        LruPolicy<String, Integer> policy = new LruPolicy<>();

        CacheEntry<String, Integer> a =
                createEntry("A", 10, 1, 5);

        CacheEntry<String, Integer> b =
                createEntry("B", 20, 2, 3);

        CacheEntry<String, Integer> c =
                createEntry("C", 30, 3, 8);

        policy.rebuild(List.of(c, a, b));

        assertSame(b, policy.selectVictim().orElseThrow());
    }

    @Test
    void rebuildUsesInsertionOrderToBreakAccessOrderTies() {

        LruPolicy<String, Integer> policy = new LruPolicy<>();

        CacheEntry<String, Integer> a =
                createEntry("A", 10, 1, 5);

        CacheEntry<String, Integer> b =
                createEntry("B", 20, 2, 5);

        policy.rebuild(List.of(b, a));

        assertSame(a, policy.selectVictim().orElseThrow());
    }

    @Test
    void rebuildingWithEmptyCollectionClearsPolicy() {

        LruPolicy<String, Integer> policy = new LruPolicy<>();

        policy.onInsert(createEntry("A", 10, 1));

        policy.rebuild(List.of());

        assertTrue(policy.selectVictim().isEmpty());
    }

    @Test
    void failedRebuildPreservesExistingPolicyState() {

        LruPolicy<String, Integer> policy = new LruPolicy<>();

        CacheEntry<String, Integer> existing =
                createEntry("A", 10, 1);

        CacheEntry<String, Integer> first =
                createEntry("B", 20, 2);

        CacheEntry<String, Integer> duplicate =
                createEntry("B", 30, 3);

        policy.onInsert(existing);

        assertThrows(
                IllegalArgumentException.class,
                () -> policy.rebuild(List.of(first, duplicate))
        );

        assertSame(existing, policy.selectVictim().orElseThrow());
    }

    @Test
    void rejectsNullEntries() {

        LruPolicy<String, Integer> policy = new LruPolicy<>();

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
            long insertionOrder
    ) {
        return createEntry(key, value, insertionOrder, insertionOrder);
    }

    private CacheEntry<String, Integer> createEntry(
            String key,
            Integer value,
            long insertionOrder,
            long lastAccessOrder
    ) {
        return new CacheEntry<>(
                key,
                value,
                insertionOrder,
                lastAccessOrder,
                1
        );
    }
}
