package com.ticketflow.aiassistantservice.conversation;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;

class ConversationStoreTest {

    private static ConversationStore store(Duration ttl, int max) {
        return new ConversationStore(ttl, max, Clock.systemUTC());
    }

    @Test
    void remembersTheLastListedEvents() {
        ConversationStore store = store(Duration.ofMinutes(30), 100);

        store.remember("a", List.of(1L, 2L));

        assertThat(store.lastEventIds("a")).containsExactly(1L, 2L);
        assertThat(store.lastEventIds("other")).isEmpty();
    }

    @Test
    void resetForgetsTheConversation() {
        ConversationStore store = store(Duration.ofMinutes(30), 100);
        store.remember("a", List.of(1L));

        store.reset("a");

        assertThat(store.lastEventIds("a")).isEmpty();
    }

    @Test
    void anExpiredConversationIsForgotten() {
        ConversationStore store = store(Duration.ZERO, 100);
        store.remember("a", List.of(1L));

        assertThat(store.lastEventIds("a")).isEmpty();
    }

    @Test
    void theOldestConversationIsEvictedBeyondTheLimit() {
        ConversationStore store = store(Duration.ofMinutes(30), 2);
        store.remember("a", List.of(1L));
        store.remember("b", List.of(2L));
        store.remember("c", List.of(3L));

        assertThat(store.lastEventIds("a")).isEmpty();
        assertThat(store.lastEventIds("c")).containsExactly(3L);
    }
}