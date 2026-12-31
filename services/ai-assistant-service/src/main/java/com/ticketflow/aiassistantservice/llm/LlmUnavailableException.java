package com.ticketflow.aiassistantservice.llm;

// Le modèle de langage ne répond pas (Ollama arrêté, délai dépassé, réponse vide) : on se replie sur les règles.
public class LlmUnavailableException extends RuntimeException {

    public LlmUnavailableException(Throwable cause) {
        super("Modèle de langage indisponible", cause);
    }
}