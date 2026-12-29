package com.ticketflow.aiassistantservice.llm;

import com.ticketflow.aiassistantservice.model.Language;

// Assistant fondé sur un modèle de langage. Le modèle PROPOSE des appels d'outils ; le service décide :
// seuls les trois outils en lecture seule de AssistantTools existent.
public interface LlmAssistant {

    // bearerToken : jeton du client (canal web), null pour Telegram. Lève LlmUnavailableException en cas d'échec.
    String answer(String conversationId, String message, Language language, String bearerToken);

    // Efface l'historique de la conversation (FR-024)
    void forget(String conversationId);
}