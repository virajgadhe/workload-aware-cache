package io.github.virajgadhe.cachemorph.workload;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class SlidingWindowTest {

    @Test
    void newWindowIsEmpty() {
        SlidingWindow<Integer> window = new SlidingWindow<>(3);

        assertEquals(0, window.size());
        assertEquals(3, window.capacity());
        assertTrue(window.snapshot().isEmpty());
    }

    @Test
    void constructorRejectsZeroCapacity() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new SlidingWindow<Integer>(0));
    }

    @Test
    void constructorRejectsNegativeCapacity() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new SlidingWindow<Integer>(-1));
    }

    @Test
    void addRejectsNullElement() {
        SlidingWindow<String> window = new SlidingWindow<>(3);

        assertThrows(
                NullPointerException.class,
                () -> window.add(null));
    }

    @Test
    void rejectedNullElementDoesNotChangeWindow() {
        SlidingWindow<String> window = new SlidingWindow<>(2);

        window.add("A");

        assertThrows(
                NullPointerException.class,
                () -> window.add(null));

        assertEquals(1, window.size());
        assertEquals(List.of("A"), window.snapshot());
    }

    @Test
    void addingBelowCapacityEvictsNothing() {
        SlidingWindow<Integer> window = new SlidingWindow<>(3);

        assertEquals(Optional.empty(), window.add(1));
        assertEquals(Optional.empty(), window.add(2));

        assertEquals(2, window.size());
        assertEquals(List.of(1, 2), window.snapshot());
    }

    @Test
    void fillingWindowToCapacityEvictsNothing() {
        SlidingWindow<Integer> window = new SlidingWindow<>(3);

        window.add(1);
        window.add(2);

        assertEquals(Optional.empty(), window.add(3));

        assertEquals(3, window.size());
        assertEquals(List.of(1, 2, 3), window.snapshot());
    }

    @Test
    void addingToFullWindowEvictsOldestElement() {
        SlidingWindow<Integer> window = new SlidingWindow<>(3);

        window.add(1);
        window.add(2);
        window.add(3);

        assertEquals(Optional.of(1), window.add(4));

        assertEquals(3, window.size());
        assertEquals(List.of(2, 3, 4), window.snapshot());
    }

    @Test
    void keepsCorrectOrderAfterMultipleEvictions() {
        SlidingWindow<Integer> window = new SlidingWindow<>(3);
        List<Integer> evictedElements = new ArrayList<>();

        for (int value = 1; value <= 7; value++) {
            window.add(value).ifPresent(evictedElements::add);
        }

        assertEquals(List.of(1, 2, 3, 4), evictedElements);
        assertEquals(List.of(5, 6, 7), window.snapshot());
    }

    @Test
    void windowNeverExceedsCapacity() {
        SlidingWindow<Integer> window = new SlidingWindow<>(4);

        for (int value = 1; value <= 100; value++) {
            window.add(value);

            assertTrue(window.size() <= window.capacity());
            assertEquals(Math.min(value, 4), window.size());
        }

        assertEquals(List.of(97, 98, 99, 100), window.snapshot());
    }

    @Test
    void capacityOneKeepsOnlyNewestElement() {
        SlidingWindow<String> window = new SlidingWindow<>(1);

        assertEquals(Optional.empty(), window.add("A"));
        assertEquals(Optional.of("A"), window.add("B"));

        assertEquals(List.of("B"), window.snapshot());
    }

    @Test
    void duplicateElementsAreAllowed() {
        SlidingWindow<String> window = new SlidingWindow<>(2);

        window.add("A");
        window.add("A");

        assertEquals(Optional.of("A"), window.add("A"));
        assertEquals(List.of("A", "A"), window.snapshot());
    }

    @Test
    void snapshotIsImmutable() {
        SlidingWindow<Integer> window = new SlidingWindow<>(3);

        window.add(1);
        window.add(2);

        List<Integer> snapshot = window.snapshot();

        assertThrows(
                UnsupportedOperationException.class,
                () -> snapshot.add(3));

        assertThrows(
                UnsupportedOperationException.class,
                () -> snapshot.remove(0));

        assertThrows(
                UnsupportedOperationException.class,
                snapshot::clear);

        assertEquals(List.of(1, 2), window.snapshot());
    }

    @Test
    void snapshotIsNotAffectedByLaterChanges() {
        SlidingWindow<Integer> window = new SlidingWindow<>(2);

        window.add(1);
        window.add(2);

        List<Integer> snapshot = window.snapshot();

        window.add(3);

        assertEquals(List.of(1, 2), snapshot);
        assertEquals(List.of(2, 3), window.snapshot());
    }
}
