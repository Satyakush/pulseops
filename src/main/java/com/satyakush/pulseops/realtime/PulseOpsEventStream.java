package com.satyakush.pulseops.realtime;

import org.springframework.stereotype.Component;
import jakarta.annotation.PreDestroy;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArraySet;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

@Component
public class PulseOpsEventStream {
    static final int REPLAY_CAPACITY = 100;

    private final Set<SseEmitter> emitters = new CopyOnWriteArraySet<>();
    private final Deque<PulseOpsEvent> recentEvents = new ArrayDeque<>();
    private final ScheduledExecutorService heartbeat = Executors.newSingleThreadScheduledExecutor();

    public PulseOpsEventStream() {
        heartbeat.scheduleAtFixedRate(this::sendHeartbeat, 30, 30, TimeUnit.SECONDS);
    }

    public synchronized SseEmitter subscribe() {
        return subscribe(null);
    }

    public synchronized SseEmitter subscribe(String lastEventId) {
        SseEmitter emitter = new SseEmitter(0L);
        emitters.add(emitter);
        emitter.onCompletion(() -> emitters.remove(emitter));
        emitter.onTimeout(() -> emitters.remove(emitter));
        emitter.onError(error -> emitters.remove(emitter));

        eventsAfter(lastEventId).forEach(event -> sendEvent(emitter, event));
        return emitter;
    }

    /**
     * Returns buffered events after a known event ID. An unknown or expired cursor
     * intentionally returns an empty list; clients should refresh their snapshot.
     */
    synchronized List<PulseOpsEvent> eventsAfter(String lastEventId) {
        if (lastEventId == null || lastEventId.isBlank()) {
            return List.of();
        }

        final UUID cursor;
        try {
            cursor = UUID.fromString(lastEventId);
        } catch (IllegalArgumentException exception) {
            return List.of();
        }

        List<PulseOpsEvent> replay = new ArrayList<>();
        boolean cursorFound = false;
        for (PulseOpsEvent event : recentEvents) {
            if (cursorFound) {
                replay.add(event);
            } else if (event.id().equals(cursor)) {
                cursorFound = true;
            }
        }
        return cursorFound ? List.copyOf(replay) : List.of();
    }

    @PreDestroy
    void shutdown() {
        heartbeat.shutdownNow();
        emitters.forEach(SseEmitter::complete);
        emitters.clear();
    }

    public int subscriberCount() { return emitters.size(); }

    private void sendHeartbeat() {
        for (SseEmitter emitter : emitters) {
            try {
                emitter.send(SseEmitter.event().name("HEARTBEAT").data("ok"));
            } catch (IOException ex) {
                emitter.completeWithError(ex);
                emitters.remove(emitter);
            }
        }
    }

    private void sendEvent(SseEmitter emitter, PulseOpsEvent event) {
        try {
            emitter.send(SseEmitter.event().name(event.type().name())
                    .id(event.id().toString()).data(event));
        } catch (IOException ex) {
            emitter.completeWithError(ex);
            emitters.remove(emitter);
        }
    }

    public synchronized void broadcast(PulseOpsEvent event) {
        recentEvents.addLast(event);
        while (recentEvents.size() > REPLAY_CAPACITY) {
            recentEvents.removeFirst();
        }
        emitters.forEach(emitter -> sendEvent(emitter, event));
    }
}
