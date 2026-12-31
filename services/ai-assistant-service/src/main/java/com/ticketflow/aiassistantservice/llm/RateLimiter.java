package com.ticketflow.aiassistantservice.llm;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;

// Limite de débit par conversation, en fenêtre glissante, en mémoire. max <= 0 : pas de limite.
public class RateLimiter {

    private static final int PRUNE_THRESHOLD = 10_000;

    private final int max;
    private final Duration window;
    private final Clock clock;
    private final Map<String, Deque<Instant>> hits = new HashMap<>();

    public RateLimiter(int max, Duration window, Clock clock) {
        this.max = max;
        this.window = window;
        this.clock = clock;
    }

    public static RateLimiter unlimited() {
        return new RateLimiter(0, Duration.ofMinutes(1), Clock.systemUTC());
    }

    // true si la requête est acceptée, false si la limite est atteinte
    public synchronized boolean tryAcquire(String key) {
        if (max <= 0) {
            return true;
        }
        Instant now = clock.instant();
        Instant limit = now.minus(window);
        Deque<Instant> queue = hits.computeIfAbsent(key, k -> new ArrayDeque<>());
        while (!queue.isEmpty() && !queue.peekFirst().isAfter(limit)) {
            queue.pollFirst();
        }
        if (queue.size() >= max) {
            return false;
        }
        queue.addLast(now);
        if (hits.size() > PRUNE_THRESHOLD) {
            hits.values().removeIf(q -> q.isEmpty() || !q.peekLast().isAfter(limit));
        }
        return true;
    }
}