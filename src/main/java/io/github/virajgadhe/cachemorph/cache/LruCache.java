package io.github.virajgadhe.cachemorph.cache;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

public final class LruCache<K, V> {

    private final int capacity;
    private final Map<K, Node<K, V>> cache;

    private final Node<K, V> head;
    private final Node<K, V> tail;

    private static final class Node<K, V> {

        private final K key;
        private V value;

        private Node<K, V> previous;
        private Node<K, V> next;

        private Node(K key, V value) {
            this.key = key;
            this.value = value;
        }
    }

    public LruCache(int capacity) {

        if (capacity <= 0) {
            throw new IllegalArgumentException(
                    "Cache capacity must be greater than zero"
            );
        }

        this.capacity = capacity;
        this.cache = new HashMap<>();

        head = new Node<>(null, null);
        tail = new Node<>(null, null);

        head.next = tail;
        tail.previous = head;
    }

    public void put(K key, V value) {

        Objects.requireNonNull(key, "Key cannot be null");
        Objects.requireNonNull(value, "Value cannot be null");

        Node<K, V> node = cache.get(key);

        // Update existing entry and mark it as recently used.
        if (node != null) {
            node.value = value;
            moveToHead(node);
            return;
        }

        // Evict the least recently used entry.
        if (cache.size() == capacity) {

            Node<K, V> leastRecentlyUsed = tail.previous;

            removeNode(leastRecentlyUsed);
            cache.remove(leastRecentlyUsed.key);
        }

        // Insert the new entry at the most recently used position.
        Node<K, V> newNode = new Node<>(key, value);

        cache.put(key, newNode);
        addAfterHead(newNode);
    }

    public Optional<V> get(K key) {

        Objects.requireNonNull(key, "Key cannot be null");

        Node<K, V> node = cache.get(key);

        if (node == null) {
            return Optional.empty();
        }

        moveToHead(node);

        return Optional.of(node.value);
    }

    public boolean containsKey(K key) {

        Objects.requireNonNull(key, "Key cannot be null");

        return cache.containsKey(key);
    }

    public int size() {
        return cache.size();
    }

    public int capacity() {
        return capacity;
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

        node.previous = null;
        node.next = null;
    }

    private void moveToHead(Node<K, V> node) {

        removeNode(node);
        addAfterHead(node);
    }
}
