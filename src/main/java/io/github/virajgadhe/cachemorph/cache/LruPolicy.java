package io.github.virajgadhe.cachemorph.cache;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

public final class LruPolicy<K, V> implements ReplacementPolicy<K, V> {

    private final Map<K, Node<K, V>> nodes;

    // Sentinel nodes simplify insertion and removal.
    // The most recently used entry stays near head.
    // The least recently used entry stays near tail.
    private final Node<K, V> head;
    private final Node<K, V> tail;

    private static final class Node<K, V> {

        private final CacheEntry<K, V> entry;

        private Node<K, V> previous;
        private Node<K, V> next;

        private Node(CacheEntry<K, V> entry) {
            this.entry = entry;
        }
    }

    public LruPolicy() {

        nodes = new HashMap<>();

        head = new Node<>(null);
        tail = new Node<>(null);

        head.next = tail;
        tail.previous = head;
    }

    @Override
    public void onInsert(CacheEntry<K, V> entry) {

        Objects.requireNonNull(entry, "Entry cannot be null");

        if (nodes.containsKey(entry.getKey())) {
            throw new IllegalArgumentException(
                    "Entry already exists in LRU policy"
            );
        }

        Node<K, V> node = new Node<>(entry);

        nodes.put(entry.getKey(), node);
        addAfterHead(node);
    }

    @Override
    public void onAccess(CacheEntry<K, V> entry) {

        Node<K, V> node = findNode(entry);

        // Move the accessed entry to the most recently used position.
        moveToHead(node);
    }

    @Override
    public void onRemove(CacheEntry<K, V> entry) {

        Node<K, V> node = findNode(entry);

        removeNode(node);
        nodes.remove(entry.getKey());
    }

    @Override
    public Optional<CacheEntry<K, V>> selectVictim() {

        // The entry immediately before tail is the least recently used.
        Node<K, V> leastRecentlyUsed = tail.previous;

        if (leastRecentlyUsed == head) {
            return Optional.empty();
        }

        return Optional.of(leastRecentlyUsed.entry);
    }

    @Override
    public void rebuild(Collection<CacheEntry<K, V>> entries) {

        Objects.requireNonNull(entries, "Entries cannot be null");

        ArrayList<CacheEntry<K, V>> orderedEntries =
                new ArrayList<>(entries);

        Set<K> keys = new HashSet<>();

        // Validate entries before modifying the current policy state.
        for (CacheEntry<K, V> entry : orderedEntries) {

            Objects.requireNonNull(entry, "Entry cannot be null");

            if (!keys.add(entry.getKey())) {
                throw new IllegalArgumentException(
                        "Duplicate cache entry key"
                );
            }
        }

        // Sort by access history, using insertion order as a tie-breaker.
        orderedEntries.sort(
                Comparator.comparingLong(
                        (CacheEntry<K, V> entry) ->
                                entry.getLastAccessOrder()
                ).thenComparingLong(
                        entry -> entry.getInsertionOrder()
                )
        );

        // Reset the existing policy state.
        nodes.clear();

        head.next = tail;
        tail.previous = head;

        // Reconstruct the LRU list.
        for (CacheEntry<K, V> entry : orderedEntries) {
            onInsert(entry);
        }
    }

    private Node<K, V> findNode(CacheEntry<K, V> entry) {

        Objects.requireNonNull(entry, "Entry cannot be null");

        Node<K, V> node = nodes.get(entry.getKey());

        if (node == null || node.entry != entry) {
            throw new IllegalStateException(
                    "Entry is not registered in LRU policy"
            );
        }

        return node;
    }

    private void addAfterHead(Node<K, V> node) {

        node.previous = head;
        node.next = head.next;

        head.next.previous = node;
        head.next = node;
    }

    private void removeNode(Node<K, V> node) {

        node.previous.next = node.next;
        node.next.previous = node.previous;

        // Clear references after detaching the node.
        node.previous = null;
        node.next = null;
    }

    private void moveToHead(Node<K, V> node) {

        removeNode(node);
        addAfterHead(node);
    }
}
