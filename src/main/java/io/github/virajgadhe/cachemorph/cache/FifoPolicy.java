package io.github.virajgadhe.cachemorph.cache;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashSet;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

public final class FifoPolicy<K, V> implements ReplacementPolicy<K, V> {

    private final Deque<CacheEntry<K, V>> insertionOrder;
    private final Set<K> registeredKeys;

    public FifoPolicy() {
        this.insertionOrder = new ArrayDeque<>();
        this.registeredKeys = new HashSet<>();
    }

    @Override
    public ReplacementPolicyType getType() {
        return ReplacementPolicyType.FIFO;
    }

    @Override
    public void onInsert(CacheEntry<K, V> entry) {

        Objects.requireNonNull(entry, "Entry cannot be null");

        if (!registeredKeys.add(entry.getKey())) {
            throw new IllegalArgumentException(
                    "An entry with this key is already registered");
        }

        insertionOrder.addLast(entry);
    }

    @Override
    public void onAccess(CacheEntry<K, V> entry) {

        Objects.requireNonNull(entry, "Entry cannot be null");

        // FIFO does not change its eviction order on access.
    }

    @Override
    public void onRemove(CacheEntry<K, V> entry) {

        Objects.requireNonNull(entry, "Entry cannot be null");

        if (insertionOrder.peekFirst() == entry) {
            insertionOrder.removeFirst();
            registeredKeys.remove(entry.getKey());
            return;
        }

        if (!insertionOrder.remove(entry)) {
            throw new IllegalStateException(
                    "Entry is not registered in FIFO policy");
        }

        registeredKeys.remove(entry.getKey());
    }

    @Override
    public Optional<CacheEntry<K, V>> selectVictim() {
        return Optional.ofNullable(insertionOrder.peekFirst());
    }

    @Override
    public void rebuild(Collection<CacheEntry<K, V>> entries) {

        Objects.requireNonNull(entries, "Entries cannot be null");

        ArrayList<CacheEntry<K, V>> orderedEntries = new ArrayList<>(entries);

        Set<K> rebuiltKeys = new HashSet<>();

        // Validate entries before modifying the current policy state.
        for (CacheEntry<K, V> entry : orderedEntries) {

            Objects.requireNonNull(entry, "Entry cannot be null");

            if (!rebuiltKeys.add(entry.getKey())) {
                throw new IllegalArgumentException(
                        "Duplicate cache entry key");
            }
        }

        // Restore the original insertion order.
        orderedEntries.sort(
                Comparator.comparingLong(CacheEntry::getInsertionOrder));

        insertionOrder.clear();
        registeredKeys.clear();

        for (CacheEntry<K, V> entry : orderedEntries) {
            insertionOrder.addLast(entry);
            registeredKeys.add(entry.getKey());
        }
    }
}
