package com.ticketflow.aiassistantservice.conversation;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

// Mémoire temporaire : seulement les identifiants de la dernière liste d'événements, en mémoire vive,
// avec une durée de vie limitée. Aucun contenu de message n'est conservé.
public class ConversationStore {

    private record Entry(List<Long> eventIds, Instant seenAt) {
    }

    private final Duration ttl;
    private final Clock clock;
    private final Map<String, Entry> entries;

    public ConversationStore(Duration ttl, int maxEntries, Clock clock) {
        this.ttl = ttl;
        this.clock = clock;
        this.entries = new LinkedHashMap<>(16, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<String, ConversationStore.Entry> eldest){
                return size() > maxEntries;
            }
        };
    }

    public synchronized List<Long> lastEventIds(String conversationId) {
        Entry entry = entries.get(conversationId);
        if (entry == null) {
            return List.of();
        }
        if (!clock.instant().isBefore(entry.seenAt().plus(ttl))) {
            entries.remove(conversationId);
            return List.of();
        }
        return entry.eventIds();
    }

    public synchronized void remember(String conversationId, List<Long> eventIds) {
        entries.put(conversationId, new Entry(List.copyOf(eventIds), clock.instant()));
    }

    public synchronized void reset(String conversationId) {
        entries.remove(conversationId);
    }
}