package com.satyakush.pulseops.realtime;

import org.junit.jupiter.api.Test;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PulseOpsEventReplayTest {

    private PulseOpsEvent event(int sequence) {
        return new PulseOpsEvent(
                UUID.nameUUIDFromBytes(("event-" + sequence).getBytes()),
                PulseOpsEventType.INCIDENT_CREATED,
                "incident",
                UUID.nameUUIDFromBytes(("incident-" + sequence).getBytes()),
                OffsetDateTime.parse("2026-12-24T10:00:00Z").plusSeconds(sequence));
    }

    @Test
    void replaysOnlyEventsAfterKnownCursorInOriginalOrder() {
        PulseOpsEventStream stream = new PulseOpsEventStream();
        try {
            PulseOpsEvent first = event(1);
            PulseOpsEvent second = event(2);
            PulseOpsEvent third = event(3);
            stream.broadcast(first);
            stream.broadcast(second);
            stream.broadcast(third);

            assertEquals(List.of(third), stream.eventsAfter(second.id().toString()));
        } finally {
            stream.shutdown();
        }
    }

    @Test
    void unknownOrMalformedCursorDoesNotReplayUnrelatedEvents() {
        PulseOpsEventStream stream = new PulseOpsEventStream();
        try {
            stream.broadcast(event(1));
            assertTrue(stream.eventsAfter("not-a-uuid").isEmpty());
            assertTrue(stream.eventsAfter(UUID.randomUUID().toString()).isEmpty());
            assertTrue(stream.eventsAfter(null).isEmpty());
        } finally {
            stream.shutdown();
        }
    }

    @Test
    void replayBufferRetainsOnlyMostRecentHundredEvents() {
        PulseOpsEventStream stream = new PulseOpsEventStream();
        try {
            IntStream.range(0, 105).mapToObj(this::event).forEach(stream::broadcast);
            List<PulseOpsEvent> replay = stream.eventsAfter(event(4).id().toString());

            assertEquals(100, replay.size());
            assertEquals(event(5).id(), replay.getFirst().id());
            assertEquals(event(104).id(), replay.getLast().id());
        } finally {
            stream.shutdown();
        }
    }
}
