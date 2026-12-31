package com.ticketflow.mcptoolserver.controllers;

import com.ticketflow.mcptoolserver.mcp.McpHandler;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Map;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

// Point d'entrée MCP (Streamable HTTP). GET renvoie 405 : pas de flux SSE dans cette version.
@RestController
public class McpController {

    private static final Logger log = LoggerFactory.getLogger(McpController.class);

    private final McpHandler handler;
    private final byte[] apiKey;

    // La clé vient de la variable d'environnement TICKETFLOW_MCP_API_KEY, jamais du dépôt.
    public McpController(McpHandler handler, @Value("${ticketflow.mcp.api-key:}") String apiKey) {
        this.handler = handler;
        this.apiKey = apiKey == null ? new byte[0] : apiKey.getBytes(StandardCharsets.UTF_8);
        if (this.apiKey.length == 0) {
            log.warn("TICKETFLOW_MCP_API_KEY n'est pas définie : toutes les requêtes MCP seront refusées (401)");
        }
    }

    @PostMapping(path = "/mcp", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Object> post(
            @RequestBody Map<String, Object> body,
            @RequestHeader(value = "X-API-Key", required = false) String key,
            @RequestHeader(value = "Origin", required = false) String origin) {
        // Un navigateur envoie toujours Origin : ce service n'est pas fait pour lui (protection DNS rebinding)
        if (origin != null) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("error", "origin refusée"));
        }
        if (!authorized(key)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("error", "clé de service invalide"));
        }
        Optional<Map<String, Object>> response = handler.handle(body);
        return response.<ResponseEntity<Object>>map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.accepted().build());
    }

    // Comparaison en temps constant ; une clé non configurée refuse tout.
    private boolean authorized(String key) {
        if (apiKey.length == 0 || key == null) {
            return false;
        }
        return MessageDigest.isEqual(apiKey, key.getBytes(StandardCharsets.UTF_8));
    }
}