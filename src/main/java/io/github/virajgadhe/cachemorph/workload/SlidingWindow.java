package io.github.virajgadhe.cachemorph.workload;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

public final class SlidingWindow<E> {

    private final int capacity;
    private final Deque<E> elements;

    public SlidingWindow(int capacity) {

        if (capacity <= 0) {
            throw new IllegalArgumentException(
                    "Window capacity must be greater than zero");
        }

        this.capacity = capacity;
        this.elements = new ArrayDeque<>();
    }

    /**
     * Adds an element as the newest entry of the window.
     *
     * @return the evicted oldest element when the window was full,
     *         otherwise an empty Optional
     */
    public Optional<E> add(E element) {

        Objects.requireNonNull(element, "Element cannot be null");

        E evictedElement = null;

        if (elements.size() == capacity) {
            evictedElement = elements.removeFirst();
        }

        elements.addLast(element);

        return Optional.ofNullable(evictedElement);
    }

    // Returns an immutable copy ordered from oldest to newest.
    public List<E> snapshot() {
        return List.copyOf(elements);
    }

    public int size() {
        return elements.size();
    }

    public int capacity() {
        return capacity;
    }
}
