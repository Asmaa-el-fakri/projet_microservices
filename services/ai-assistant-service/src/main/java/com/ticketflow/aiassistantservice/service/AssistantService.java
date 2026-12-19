package com.ticketflow.aiassistantservice.service;

import com.ticketflow.aiassistantservice.conversation.ConversationStore;
import com.ticketflow.aiassistantservice.mcp.McpUnavailableException;
import com.ticketflow.aiassistantservice.mcp.ToolExecutor;
import com.ticketflow.aiassistantservice.model.AssistantModel;
import com.ticketflow.aiassistantservice.model.Decision;
import com.ticketflow.aiassistantservice.model.Language;
import com.ticketflow.aiassistantservice.model.ToolNames;
import com.ticketflow.aiassistantservice.model.ToolResult;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
public class AssistantService {

    private static final Logger log = LoggerFactory.getLogger(AssistantService.class);

    public static final int MAX_MESSAGE = 1000;

    private final AssistantModel model;
    private final ToolExecutor tools;
    private final ConversationStore store;

    public AssistantService(AssistantModel model, ToolExecutor tools, ConversationStore store) {
        this.model = model;
        this.tools = tools;
        this.store = store;
    }

    // Répond à un message. Le contenu du message n'est jamais journalisé.
    public String handle(String conversationId, String message) {
        String text = message == null ? "" : message.strip();
        String lower = text.toLowerCase(Locale.ROOT);
        if (lower.equals("/reset") || lower.equals("/forget")) {
            store.reset(conversationId);
            return "Contexte de la conversation effacé. / Conversation context cleared.";
        }
        if (lower.equals("/start")) {
            text = "bonjour";
        } else if (lower.equals("/help")) {
            text = "aide";
        }
        Language language = Language.detect(text);
        if (text.length() > MAX_MESSAGE) {
            return language.pick("Message trop long (" + MAX_MESSAGE + " caractères au plus).",
                    "Message too long (" + MAX_MESSAGE + " characters at most).");
        }
        Decision decision = model.decide(text, language, store.lastEventIds(conversationId));
        return switch (decision) {
            case Decision.Reply reply -> reply.text();
            case Decision.CallTool call -> execute(conversationId, call, language);
        };
    }

    public void reset(String conversationId) {
        store.reset(conversationId);
    }

    // Le modèle propose, l'application décide : seuls les outils de la liste blanche sont exécutés.
    private String execute(String conversationId, Decision.CallTool call, Language language) {
        if (!ToolNames.ALLOWED.contains(call.name())) {
            log.warn("Outil refusé (hors liste blanche) : {}", call.name());
            return language.pick("Je ne peux pas exécuter cette demande.", "I can't run that request.");
        }
        try {
            ToolResult result = tools.call(call.name(), call.arguments());
            if (!result.error() && ToolNames.SEARCH.equals(call.name())) {
                store.remember(conversationId, idsOf(result));
            }
            return model.summarize(call.name(), result, language);
        } catch (McpUnavailableException e) {
            return unavailable(language);
        } catch (RuntimeException e) {
            log.error("Échec de l'appel d'outil {}", call.name(), e);
            return unavailable(language);
        }
    }

    private static String unavailable(Language language) {
        return language.pick(
                "Le catalogue d'événements est momentanément indisponible. Réessaie dans quelques instants.",
                "The event catalogue is temporarily unavailable. Please try again in a moment.");
    }

    private static List<Long> idsOf(ToolResult result) {
        List<Long> ids = new ArrayList<>();
        if (result.structured() != null && result.structured().get("events") instanceof List<?> list) {
            for (Object o : list) {
                if (o instanceof java.util.Map<?, ?> m && m.get("id") instanceof Number n) {
                    ids.add(n.longValue());
                }
            }
        }
        return ids;
    }
}