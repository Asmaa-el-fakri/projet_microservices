package com.ticketflow.aiassistantservice.telegram;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.ticketflow.aiassistantservice.conversation.ConversationIds;
import com.ticketflow.aiassistantservice.service.AssistantService;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.ResponseEntity;
import tools.jackson.databind.json.JsonMapper;

@ExtendWith(MockitoExtension.class)
class TelegramWebhookTest {

    @Mock
    AssistantService assistant;

    TelegramWebhook webhook;

    @BeforeEach
    void setUp() {
        webhook = newWebhook("secret");
    }

    private TelegramWebhook newWebhook(String secret) {
        return new TelegramWebhook(assistant, JsonMapper.builder().build(), new UpdateDeduplicator(100), secret);
    }

    private static byte[] update(Long updateId, String chatType, boolean bot, String text) {
        String id = updateId == null ? "" : "\"update_id\":" + updateId + ",";
        String textPart = text == null ? "" : ",\"text\":\"" + text + "\"";
        return ("{" + id + "\"message\":{\"message_id\":1,\"from\":{\"id\":5,\"is_bot\":" + bot
                + "},\"chat\":{\"id\":123,\"type\":\"" + chatType + "\"},\"date\":1" + textPart + "}}")
                .getBytes(StandardCharsets.UTF_8);
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> bodyOf(ResponseEntity<Object> r) {
        assertThat(r.getBody()).isInstanceOf(Map.class);
        return (Map<String, Object>) r.getBody();
    }

    @Test
    void aValidMessageIsAnsweredWithASendMessageReply() {
        when(assistant.handle(ConversationIds.of("telegram", "123"), "bonjour")).thenReturn("Salut");

        ResponseEntity<Object> r = webhook.handle(update(1L, "private", false, "bonjour"), "secret");

        assertThat(r.getStatusCode().value()).isEqualTo(200);
        assertThat(bodyOf(r)).containsEntry("method", "sendMessage").containsEntry("chat_id", 123L)
                .containsEntry("text", "Salut");
    }

    @Test
    void aWrongSecretIsRefused() {
        ResponseEntity<Object> r = webhook.handle(update(1L, "private", false, "bonjour"), "autre");

        assertThat(r.getStatusCode().value()).isEqualTo(401);
        verifyNoInteractions(assistant);
    }

    @Test
    void aMissingSecretIsRefused() {
        ResponseEntity<Object> r = webhook.handle(update(1L, "private", false, "bonjour"), null);

        assertThat(r.getStatusCode().value()).isEqualTo(401);
        verifyNoInteractions(assistant);
    }

    @Test
    void anUnconfiguredSecretRefusesEverything() {
        TelegramWebhook open = newWebhook("");

        assertThat(open.handle(update(1L, "private", false, "bonjour"), "").getStatusCode().value()).isEqualTo(401);
        assertThat(open.handle(update(2L, "private", false, "bonjour"), null).getStatusCode().value()).isEqualTo(401);
        verifyNoInteractions(assistant);
    }

    @Test
    void aDuplicateUpdateIsAcknowledgedWithoutAReply() {
        when(assistant.handle(anyString(), anyString())).thenReturn("Salut");

        webhook.handle(update(7L, "private", false, "bonjour"), "secret");
        ResponseEntity<Object> second = webhook.handle(update(7L, "private", false, "bonjour"), "secret");

        assertThat(second.getStatusCode().value()).isEqualTo(200);
        assertThat(bodyOf(second)).isEmpty();
        verify(assistant, times(1)).handle(anyString(), anyString());
    }

    @Test
    void aMessageWithoutTextGetsAControlledReply() {
        ResponseEntity<Object> r = webhook.handle(update(1L, "private", false, null), "secret");

        assertThat(bodyOf(r)).containsEntry("method", "sendMessage");
        assertThat(String.valueOf(bodyOf(r).get("text"))).contains("texte");
        verifyNoInteractions(assistant);
    }

    @Test
    void aGroupConversationIsIgnored() {
        ResponseEntity<Object> r = webhook.handle(update(1L, "group", false, "bonjour"), "secret");

        assertThat(bodyOf(r)).isEmpty();
        verifyNoInteractions(assistant);
    }

    @Test
    void aMessageFromABotIsIgnored() {
        ResponseEntity<Object> r = webhook.handle(update(1L, "private", true, "bonjour"), "secret");

        assertThat(bodyOf(r)).isEmpty();
        verifyNoInteractions(assistant);
    }

    @Test
    void aTooLargeBodyIsRefused() {
        ResponseEntity<Object> r = webhook.handle(new byte[TelegramWebhook.MAX_BODY + 1], "secret");

        assertThat(r.getStatusCode().value()).isEqualTo(413);
        verifyNoInteractions(assistant);
    }

    @Test
    void anInvalidJsonBodyIsRefused() {
        ResponseEntity<Object> r = webhook.handle("pas du json".getBytes(StandardCharsets.UTF_8), "secret");

        assertThat(r.getStatusCode().value()).isEqualTo(400);
        verifyNoInteractions(assistant);
    }

    @Test
    void anUpdateWithoutIdentifierIsRefused() {
        ResponseEntity<Object> r = webhook.handle(update(null, "private", false, "bonjour"), "secret");

        assertThat(r.getStatusCode().value()).isEqualTo(400);
        verifyNoInteractions(assistant);
    }

    @Test
    void anAssistantFailureGivesAControlledFallback() {
        when(assistant.handle(anyString(), anyString())).thenThrow(new RuntimeException("boom"));

        ResponseEntity<Object> r = webhook.handle(update(1L, "private", false, "bonjour"), "secret");

        assertThat(r.getStatusCode().value()).isEqualTo(200);
        assertThat(String.valueOf(bodyOf(r).get("text"))).contains("technique");
    }
}
