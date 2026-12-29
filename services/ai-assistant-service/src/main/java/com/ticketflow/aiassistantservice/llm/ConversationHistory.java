package com.ticketflow.aiassistantservice.llm;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

// Mémoire temporaire de l'utilisateur pour le modèle de langage : les derniers échanges, en mémoire vive,
// avec une durée de vie limitée (FR-024). Rien n'est écrit sur disque ; /reset l'efface.
public class ConversationHistory {

    private static final int MAX_USER_CHARS = 500;
    private static final int MAX_ASSISTANT_CHARS = 800;

    private record Turn(String user, String assistant) {
    }

    private record Entry(List<Turn> turns, Instant seenAt) {
    }

    private final Duration ttl;
    private final int maxTurns;
    private final Clock clock;
    private final Map<String, Entry> entries;

    public ConversationHistory(Duration ttl, int maxTurns, int maxConversations, Clock clock) {
        this.ttl = ttl;
        this.maxTurns = maxTurns;
        this.clock = clock;
        this.entries = new LinkedHashMap<>(16, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<String, ConversationHistory.Entry> eldest) {
                return size() > maxConversations;
            }
        };
    }

    public synchronized void append(String conversationId, String user, String assistant) {
        List<Turn> turns = new ArrayList<>(active(conversationId));
        turns.add(new Turn(cut(user, MAX_USER_CHARS), cut(assistant, MAX_ASSISTANT_CHARS)));
        while (turns.size() > maxTurns) {
            turns.remove(0);
        }
        entries.put(conversationId, new Entry(List.copyOf(turns), clock.instant()));
    }

    // Texte prêt à être placé dans le prompt ; vide s'il n'y a pas d'historique
    public synchronized String render(String conversationId) {
        StringBuilder sb = new StringBuilder();
        for (Turn t : active(conversationId)) {
            sb.append("Utilisateur : ").append(t.user()).append('\n');
            sb.append("Assistant : ").append(t.assistant()).append('\n');
        }
        return sb.toString();
    }

    public synchronized void reset(String conversationId) {
        entries.remove(conversationId);
    }

    private List<Turn> active(String conversationId) {
        Entry entry = entries.get(conversationId);
        if (entry == null) {
            return List.of();
        }
        if (!clock.instant().isBefore(entry.seenAt().plus(ttl))) {
            entries.remove(conversationId);
            return List.of();
        }
        return entry.turns();
    }

    private static String cut(String s, int max) {
        String t = s == null ? "" : s.strip();
        return t.length() > max ? t.substring(0, max) : t;
    }
}
