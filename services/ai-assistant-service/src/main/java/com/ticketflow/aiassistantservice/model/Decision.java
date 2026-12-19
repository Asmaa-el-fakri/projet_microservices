package com.ticketflow.aiassistantservice.model;

import java.util.Map;

// Ce que le modèle propose : répondre directement, ou demander l'exécution d'un outil.
public sealed interface Decision {

    record Reply(String text) implements Decision {
    }

    record CallTool(String name, Map<String, Object> arguments) implements Decision {
    }
}