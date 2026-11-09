package io.github.virajgadhe.cachemorph.cache;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CacheEventTest {

    @Test
    void createsValidGetHitEvent() {

        CacheEvent<String> event = new CacheEvent<>(
                1,
                CacheEvent.Operation.GET,
                "A",
                CacheEvent.Outcome.HIT);

        assertEquals(1, event.sequence());
        assertEquals(CacheEvent.Operation.GET, event.operation());
        assertEquals("A", event.key());
        assertEquals(CacheEvent.Outcome.HIT, event.outcome());
    }

    @Test
    void createsValidGetMissEvent() {

        CacheEvent<String> event = new CacheEvent<>(
                2,
                CacheEvent.Operation.GET,
                "B",
                CacheEvent.Outcome.MISS);

        assertEquals(CacheEvent.Outcome.MISS, event.outcome());
    }

    @Test
    void createsValidPutInsertEvent() {

        CacheEvent<String> event = new CacheEvent<>(
                3,
                CacheEvent.Operation.PUT,
                "C",
                CacheEvent.Outcome.INSERT);

        assertEquals(CacheEvent.Outcome.INSERT, event.outcome());
    }

    @Test
    void createsValidPutUpdateEvent() {

        CacheEvent<String> event = new CacheEvent<>(
                4,
                CacheEvent.Operation.PUT,
                "D",
                CacheEvent.Outcome.UPDATE);

        assertEquals(CacheEvent.Outcome.UPDATE, event.outcome());
    }

    @Test
    void rejectsNonPositiveSequence() {

        assertThrows(
                IllegalArgumentException.class,
                () -> new CacheEvent<>(
                        0,
                        CacheEvent.Operation.GET,
                        "A",
                        CacheEvent.Outcome.HIT));

        assertThrows(
                IllegalArgumentException.class,
                () -> new CacheEvent<>(
                        -1,
                        CacheEvent.Operation.GET,
                        "A",
                        CacheEvent.Outcome.HIT));
    }

    @Test
    void rejectsNullOperation() {

        assertThrows(
                NullPointerException.class,
                () -> new CacheEvent<String>(
                        1, null, "A", CacheEvent.Outcome.HIT));
    }

    @Test
    void rejectsNullKey() {

        assertThrows(
                NullPointerException.class,
                () -> new CacheEvent<String>(
                        1,
                        CacheEvent.Operation.GET,
                        null,
                        CacheEvent.Outcome.HIT));
    }

    @Test
    void rejectsNullOutcome() {

        assertThrows(
                NullPointerException.class,
                () -> new CacheEvent<String>(
                        1,
                        CacheEvent.Operation.GET,
                        "A",
                        null));
    }

    @Test
    void rejectsPutOutcomeForGetOperation() {

        assertThrows(
                IllegalArgumentException.class,
                () -> new CacheEvent<>(
                        1,
                        CacheEvent.Operation.GET,
                        "A",
                        CacheEvent.Outcome.INSERT));
    }

    @Test
    void rejectsGetOutcomeForPutOperation() {

        assertThrows(
                IllegalArgumentException.class,
                () -> new CacheEvent<>(
                        1,
                        CacheEvent.Operation.PUT,
                        "A",
                        CacheEvent.Outcome.HIT));
    }
}
