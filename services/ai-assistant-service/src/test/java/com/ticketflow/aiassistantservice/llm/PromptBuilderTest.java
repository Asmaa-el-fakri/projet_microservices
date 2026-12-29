package com.ticketflow.aiassistantservice.llm;

import static org.assertj.core.api.Assertions.assertThat;

import com.ticketflow.aiassistantservice.model.Language;
import org.junit.jupiter.api.Test;

class PromptBuilderTest {

    @Test
    void theSystemPromptForbidsActionsAndTheDisclosureOfSecrets() {
        assertThat(PromptBuilder.SYSTEM).contains("lecture seule").contains("jamais").contains("jeton");
    }

    @Test
    void theUserPromptWithoutHistoryAsksForAFrenchAnswer() {
        String prompt = PromptBuilder.userPrompt("", "événements à Rabat", Language.FR);

        assertThat(prompt).contains("français").contains("événements à Rabat").doesNotContain("Historique");
    }

    @Test
    void theUserPromptWithHistoryAsksForAnEnglishAnswer() {
        String prompt = PromptBuilder.userPrompt("Utilisateur : hi\nAssistant : hello\n", "free events", Language.EN);

        assertThat(prompt).contains("Historique récent").contains("Utilisateur : hi").contains("anglais")
                .contains("free events");
    }
}