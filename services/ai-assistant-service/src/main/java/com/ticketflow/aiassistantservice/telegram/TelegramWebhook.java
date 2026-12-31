package com.ticketflow.aiassistantservice.telegram;

import com.ticketflow.aiassistantservice.conversation.ConversationIds;
import com.ticketflow.aiassistantservice.service.AssistantService;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.LinkedHashMap;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

// Réception des updates Telegram. La réponse part dans la réponse HTTP du webhook (méthode sendMessage) :
// aucun jeton de bot n'est nécessaire, et l'ensemble se teste avec curl.
@Component
public class TelegramWebhook {

    private static final Logger log = LoggerFactory.getLogger(TelegramWebhook.class);

    public static final int MAX_BODY = 64 * 1024;
    private static final int MAX_REPLY = 3500;
    private static final String FALLBACK =
            "Un problème technique m'empêche de répondre. Réessaie dans quelques instants.";

    private final AssistantService assistant;
    private final JsonMapper json;
    private final UpdateDeduplicator deduplicator;
    private final byte[] secret;

    // Le secret vient de la variable d'environnement TICKETFLOW_TELEGRAM_WEBHOOK_SECRET, jamais du dépôt.
    public TelegramWebhook(AssistantService assistant, JsonMapper json, UpdateDeduplicator deduplicator,
                           @Value("${ticketflow.telegram.webhook-secret:}") String secret) {
        this.assistant = assistant;
        this.json = json;
        this.deduplicator = deduplicator;
        this.secret = secret == null ? new byte[0] : secret.getBytes(StandardCharsets.UTF_8);
        if (this.secret.length == 0) {
            log.warn("TICKETFLOW_TELEGRAM_WEBHOOK_SECRET n'est pas définie : le webhook refusera toutes les requêtes");
        }
    }

    public ResponseEntity<Object> handle(byte[] body, String secretHeader) {
        if (!authorized(secretHeader)) {
            return ResponseEntity.status(401).body(Map.of("error", "secret invalide"));
        }
        if (body.length > MAX_BODY) {
            return ResponseEntity.status(413).body(Map.of("error", "requête trop volumineuse"));
        }
        TelegramUpdate update;
        try {
            update = json.readValue(body, TelegramUpdate.class);
        } catch (RuntimeException e) {
            return ResponseEntity.status(400).body(Map.of("error", "JSON invalide"));
        }
        if (update == null || update.updateId() == null) {
            return ResponseEntity.status(400).body(Map.of("error", "update_id manquant"));
        }
        if (!deduplicator.firstTime(update.updateId())) {
            log.info("Update {} déjà traitée : ignorée", update.updateId());
            return ack();
        }
        TelegramUpdate.TelegramMessage m = update.message();
        // Autres types d'updates (message modifié, bouton...), conversations de groupe, messages de robots : acquittés
        if (m == null || m.chat() == null || m.chat().id() == null || !"private".equals(m.chat().type())
                || (m.from() != null && Boolean.TRUE.equals(m.from().isBot()))) {
            return ack();
        }
        long chatId = m.chat().id();
        if (m.text() == null || m.text().isBlank()) {
            return reply(chatId, "Je ne comprends que les messages texte pour le moment.");
        }
        String answer;
        try {
            answer = assistant.handle(ConversationIds.of("telegram", String.valueOf(chatId)), m.text());
        } catch (RuntimeException e) {
            log.error("Échec du traitement de l'update {}", update.updateId(), e);
            answer = FALLBACK;
        }
        return reply(chatId, answer);
    }

    private boolean authorized(String header) {
        if (secret.length == 0 || header == null) {
            return false;
        }
        return MessageDigest.isEqual(secret, header.getBytes(StandardCharsets.UTF_8));
    }

    private static ResponseEntity<Object> ack() {
        return ResponseEntity.ok(Map.of());
    }

    private static ResponseEntity<Object> reply(long chatId, String text) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("method", "sendMessage");
        body.put("chat_id", chatId);
        body.put("text", text.length() > MAX_REPLY ? text.substring(0, MAX_REPLY) : text);
        return ResponseEntity.ok(body);
    }
}