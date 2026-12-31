package com.ticketflow.aiassistantservice.service;

import com.ticketflow.aiassistantservice.conversation.ConversationStore;
import com.ticketflow.aiassistantservice.llm.ActionGuard;
import com.ticketflow.aiassistantservice.llm.LlmAssistant;
import com.ticketflow.aiassistantservice.llm.RateLimiter;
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
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

@Service
public class AssistantService {

    private static final Logger log = LoggerFactory.getLogger(AssistantService.class);

    public static final int MAX_MESSAGE = 1000;

    private final AssistantModel model;
    private final ToolExecutor tools;
    private final ConversationStore store;
    private final Optional<LlmAssistant> llm;
    private final RateLimiter limiter;

    // Sans modèle de langage ni limite : le moteur à règles seul
    public AssistantService(AssistantModel model, ToolExecutor tools, ConversationStore store) {
        this(model, tools, store, Optional.empty(), RateLimiter.unlimited());
    }

    @Autowired
    public AssistantService(AssistantModel model, ToolExecutor tools, ConversationStore store,
                            Optional<LlmAssistant> llm, RateLimiter limiter) {
        this.model = model;
        this.tools = tools;
        this.store = store;
        this.llm = llm;
        this.limiter = limiter;
    }

    public String handle(String conversationId, String message) {
        return handle(conversationId, message, null);
    }

    // Répond à un message. bearerToken : jeton du client (canal web), null sinon. Le contenu du message et le
    // jeton ne sont jamais journalisés.
    public String handle(String conversationId, String message, String bearerToken) {
        String text = message == null ? "" : message.strip();
        String lower = text.toLowerCase(Locale.ROOT);
        if (lower.equals("/reset") || lower.equals("/forget")) {
            reset(conversationId);
            return "Contexte de la conversation effacé. / Conversation context cleared.";
        }
        boolean command = false;
        if (lower.equals("/start")) {
            text = "bonjour";
            command = true;
        } else if (lower.equals("/help")) {
            text = "aide";
            command = true;
        }
        Language language = Language.detect(text);
        if (text.length() > MAX_MESSAGE) {
            return language.pick("Message trop long (" + MAX_MESSAGE + " caractères au plus).",
                    "Message too long (" + MAX_MESSAGE + " characters at most).");
        }
        if (!limiter.tryAcquire(conversationId)) {
            return language.pick("Trop de messages : attends un instant avant de réécrire.",
                    "Too many messages: please wait a moment.");
        }
        Decision rules = model.decide(text, language, store.lastEventIds(conversationId));
        return switch (rules) {
            // Le modèle propose, le service décide : une demande de catalogue que les règles comprennent
            // (ville, catégorie, gratuit, prix, dates, numéro d'événement) est exécutée directement, de façon
            // déterministe. Un petit modèle de langage oublie des filtres ou répond de mémoire.
            case Decision.CallTool call -> execute(conversationId, call, language);
            case Decision.Reply reply -> otherwise(conversationId, text, language, bearerToken, command, reply);
        };
    }

    // Tout le reste (réservations de l'utilisateur, questions libres, salutations) : modèle de langage s'il est
    // actif, sauf commande ou demande d'action (FR-018). S'il échoue, réponse des règles.
    private String otherwise(String conversationId, String text, Language language, String bearerToken,
                             boolean command, Decision.Reply rulesReply) {
        if (llm.isPresent() && !command && !ActionGuard.requestsAction(text)) {
            try {
                return llm.get().answer(conversationId, text, language, bearerToken);
            } catch (RuntimeException e) {
                log.warn("Modèle de langage indisponible, repli sur les règles : {}", e.toString());
            }
        }
        return rulesReply.text();
    }

    public void reset(String conversationId) {
        store.reset(conversationId);
        llm.ifPresent(l -> l.forget(conversationId));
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