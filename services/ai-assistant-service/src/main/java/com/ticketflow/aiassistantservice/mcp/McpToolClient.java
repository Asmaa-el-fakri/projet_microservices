package com.ticketflow.aiassistantservice.mcp;

import com.ticketflow.aiassistantservice.model.ToolNames;
import com.ticketflow.aiassistantservice.model.ToolResult;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

// Client MCP (Streamable HTTP, JSON-RPC 2.0) : poignée de main initialize, puis tools/call.
public class McpToolClient implements ToolExecutor {

    private static final Logger log = LoggerFactory.getLogger(McpToolClient.class);
    private static final String PROTOCOL_VERSION = "2025-06-18";

    private final RestClient client;
    private final String apiKey;
    private final AtomicLong ids = new AtomicLong(1);
    private volatile boolean initialized;

    public McpToolClient(RestClient client, String apiKey) {
        this.client = client;
        this.apiKey = apiKey == null ? "" : apiKey;
    }

    @Override
    public ToolResult call(String name, Map<String, Object> arguments) {
        // La liste blanche est aussi appliquée ici : même une erreur d'appel ne peut pas sortir de la liste.
        if (!ToolNames.ALLOWED.contains(name)) {
            throw new IllegalArgumentException("Outil non autorisé : " + name);
        }
        if (apiKey.isBlank()) {
            throw new McpUnavailableException("Clé de service MCP non configurée", null);
        }
        try {
            ensureInitialized();
            Map<String, Object> response = send(rpc("tools/call", Map.of("name", name, "arguments", arguments)));
            return parse(response);
        } catch (RestClientException e) {
            initialized = false;
            log.warn("Serveur d'outils MCP injoignable ou refus : {}", e.toString());
            throw new McpUnavailableException("Serveur d'outils MCP indisponible", e);
        }
    }

    private synchronized void ensureInitialized() {
        if (initialized) {
            return;
        }
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("protocolVersion", PROTOCOL_VERSION);
        params.put("capabilities", Map.of());
        params.put("clientInfo", Map.of("name", "ticketflow-ai-assistant", "version", "1.0.0"));
        send(rpc("initialize", params));
        Map<String, Object> notification = new LinkedHashMap<>();
        notification.put("jsonrpc", "2.0");
        notification.put("method", "notifications/initialized");
        client.post().uri("/mcp")
                .contentType(MediaType.APPLICATION_JSON)
                .header("X-API-Key", apiKey)
                .body(notification)
                .retrieve()
                .toBodilessEntity();
        initialized = true;
    }

    private Map<String, Object> rpc(String method, Map<String, Object> params) {
        Map<String, Object> request = new LinkedHashMap<>();
        request.put("jsonrpc", "2.0");
        request.put("id", ids.getAndIncrement());
        request.put("method", method);
        request.put("params", params);
        return request;
    }

    private Map<String, Object> send(Map<String, Object> request) {
        return client.post().uri("/mcp")
                .contentType(MediaType.APPLICATION_JSON)
                .accept(MediaType.APPLICATION_JSON, MediaType.TEXT_EVENT_STREAM)
                .header("X-API-Key", apiKey)
                .body(request)
                .retrieve()
                .body(new ParameterizedTypeReference<Map<String, Object>>() {
                });
    }

    private static ToolResult parse(Map<String, Object> response) {
        if (response == null) {
            throw new McpUnavailableException("Réponse MCP vide", null);
        }
        if (response.get("error") != null) {
            return new ToolResult(true, "Le serveur d'outils a refusé la requête.", null);
        }
        if (!(response.get("result") instanceof Map<?, ?> raw)) {
            throw new McpUnavailableException("Réponse MCP invalide", null);
        }
        boolean error = Boolean.TRUE.equals(raw.get("isError"));
        Map<String, Object> structured = null;
        if (raw.get("structuredContent") instanceof Map<?, ?> s) {
            structured = new LinkedHashMap<>();
            for (Map.Entry<?, ?> e : s.entrySet()) {
                structured.put(String.valueOf(e.getKey()), e.getValue());
            }
        }
        return new ToolResult(error, firstText(raw.get("content")), structured);
    }

    private static String firstText(Object content) {
        if (content instanceof List<?> list && !list.isEmpty() && list.get(0) instanceof Map<?, ?> first
                && first.get("text") != null) {
            return String.valueOf(first.get("text"));
        }
        return "";
    }
}