package com.ticketflow.aiassistantservice.model;

import java.util.List;

// Fournisseur de langage interchangeable. Le modèle PROPOSE un appel d'outil ; l'application le valide
// (liste blanche) et l'exécute. Pour brancher un LLM cloud, il suffit d'implémenter cette interface.
public interface AssistantModel {

    // lastEventIds : identifiants de la dernière liste affichée ("le premier" = le premier de la liste)
    Decision decide(String message, Language language, List<Long> lastEventIds);

    // Rédige la réponse finale à partir du résultat d'un outil
    String summarize(String toolName, ToolResult result, Language language);
}