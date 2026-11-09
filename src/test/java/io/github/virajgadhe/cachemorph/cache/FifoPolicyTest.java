package io.github.virajgadhe.cachemorph.cache;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class FifoPolicyTest {

    @Test
    void emptyPolicyReturnsNoVictim() {

        FifoPolicy<String, Integer> policy = new FifoPolicy<>();

        assertTrue(policy.selectVictim().isEmpty());
    }

    @Test
    void selectsOldestInsertedEntry() {

        FifoPolicy<String, Integer> policy = new FifoPolicy<>();

        CacheEntry<String, Integer> a = createEntry("A", 10, 1);
        CacheEntry<String, Integer> b = createEntry("B", 20, 2);
        CacheEntry<String, Integer> c = createEntry("C", 30, 3);

        policy.onInsert(a);
        policy.onInsert(b);
        policy.onInsert(c);

        assertSame(a, policy.selectVictim().orElseThrow());
    }

    @Test
    void accessingEntryDoesNotChangeInsertionOrder() {

        FifoPolicy<String, Integer> policy = new FifoPolicy<>();

        CacheEntry<String, Integer> a = createEntry("A", 10, 1);
        CacheEntry<String, Integer> b = createEntry("B", 20, 2);

        policy.onInsert(a);
        policy.onInsert(b);

        policy.onAccess(b);

        assertSame(a, policy.selectVictim().orElseThrow());
    }

    @Test
    void removesOldestEntry() {

        FifoPolicy<String, Integer> policy = new FifoPolicy<>();

        CacheEntry<String, Integer> a = createEntry("A", 10, 1);
        CacheEntry<String, Integer> b = createEntry("B", 20, 2);

        policy.onInsert(a);
        policy.onInsert(b);
        policy.onRemove(a);

        assertSame(b, policy.selectVictim().orElseThrow());
    }

    @Test
    void removesEntryThatIsNotAtTheFront() {

        FifoPolicy<String, Integer> policy = new FifoPolicy<>();

        CacheEntry<String, Integer> a = createEntry("A", 10, 1);
        CacheEntry<String, Integer> b = createEntry("B", 20, 2);
        CacheEntry<String, Integer> c = createEntry("C", 30, 3);

        policy.onInsert(a);
        policy.onInsert(b);
        policy.onInsert(c);

        policy.onRemove(b);

        assertSame(a, policy.selectVictim().orElseThrow());

        policy.onRemove(a);

        assertSame(c, policy.selectVictim().orElseThrow());
    }

    @Test
    void rejectsDuplicateKeys() {

        FifoPolicy<String, Integer> policy = new FifoPolicy<>();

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
    void rejectsRemovalOfUnregisteredEntry() {

        FifoPolicy<String, Integer> policy = new FifoPolicy<>();

        CacheEntry<String, Integer> a = createEntry("A", 10, 1);
        CacheEntry<String, Integer> unknown = createEntry("B", 20, 2);

        policy.onInsert(a);

        assertThrows(
                IllegalStateException.class,
                () -> policy.onRemove(unknown)
        );

        assertSame(a, policy.selectVictim().orElseThrow());
    }

    @Test
    void rebuildRestoresInsertionOrder() {

        FifoPolicy<String, Integer> policy = new FifoPolicy<>();

        CacheEntry<String, Integer> a = createEntry("A", 10, 1);
        CacheEntry<String, Integer> b = createEntry("B", 20, 2);
        CacheEntry<String, Integer> c = createEntry("C", 30, 3);

        policy.rebuild(List.of(c, a, b));

        assertSame(a, policy.selectVictim().orElseThrow());

        policy.onRemove(a);

        assertSame(b, policy.selectVictim().orElseThrow());
    }

    @Test
    void rebuildingWithEmptyCollectionClearsPolicy() {

        FifoPolicy<String, Integer> policy = new FifoPolicy<>();

        policy.onInsert(createEntry("A", 10, 1));

        policy.rebuild(List.of());

        assertTrue(policy.selectVictim().isEmpty());
    }

    @Test
    void failedRebuildPreservesExistingPolicyState() {

        FifoPolicy<String, Integer> policy = new FifoPolicy<>();

        CacheEntry<String, Integer> existing = createEntry("A", 10, 1);

        CacheEntry<String, Integer> first = createEntry("B", 20, 2);
        CacheEntry<String, Integer> duplicate = createEntry("B", 30, 3);

        policy.onInsert(existing);

        assertThrows(
                IllegalArgumentException.class,
                () -> policy.rebuild(List.of(first, duplicate))
        );

        assertSame(existing, policy.selectVictim().orElseThrow());
    }

    @Test
    void rejectsNullEntries() {

        FifoPolicy<String, Integer> policy = new FifoPolicy<>();

        assertThrows(
                NullPointerException.class,
                () -> policy.onInsert(null)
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
        return new CacheEntry<>(
                key,
                value,
                insertionOrder,
                insertionOrder,
                1
        );
    }
}
