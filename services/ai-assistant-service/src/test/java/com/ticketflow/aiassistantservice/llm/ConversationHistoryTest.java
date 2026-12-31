package com.ticketflow.aiassistantservice.llm;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import org.junit.jupiter.api.Test;

class ConversationHistoryTest {

    private static ConversationHistory history(Duration ttl, int maxTurns) {
        return new ConversationHistory(ttl, maxTurns, 100, Clock.systemUTC());
    }

    @Test
    void rendersTheTurnsInOrder() {
        ConversationHistory h = history(Duration.ofMinutes(30), 6);
        h.append("c1", "bonjour", "Salut");
        h.append("c1", "événements à Rabat", "Voici");

        String text = h.render("c1");

        assertThat(text).isEqualTo("Utilisateur : bonjour\nAssistant : Salut\n"
                + "Utilisateur : événements à Rabat\nAssistant : Voici\n");
    }

    @Test
    void keepsOnlyTheLastTurns() {
        ConversationHistory h = history(Duration.ofMinutes(30), 2);
        h.append("c1", "un", "1");
        h.append("c1", "deux", "2");
        h.append("c1", "trois", "3");

        assertThat(h.render("c1")).doesNotContain("un").contains("deux").contains("trois");
    }

    @Test
    void anExpiredConversationIsForgotten() {
        ConversationHistory h = history(Duration.ZERO, 6);
        h.append("c1", "bonjour", "Salut");

        assertThat(h.render("c1")).isEmpty();
    }

    @Test
    void resetForgetsTheConversation() {
        ConversationHistory h = history(Duration.ofMinutes(30), 6);
        h.append("c1", "bonjour", "Salut");

        h.reset("c1");

        assertThat(h.render("c1")).isEmpty();
    }
}