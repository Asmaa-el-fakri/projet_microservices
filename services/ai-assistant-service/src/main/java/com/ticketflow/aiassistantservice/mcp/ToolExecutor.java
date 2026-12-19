package com.ticketflow.aiassistantservice.mcp;

import com.ticketflow.aiassistantservice.model.ToolResult;
import java.util.Map;

public interface ToolExecutor {

    // Exécute un outil de la liste blanche. McpUnavailableException si le serveur d'outils est injoignable.
    ToolResult call(String name, Map<String, Object> arguments);
}