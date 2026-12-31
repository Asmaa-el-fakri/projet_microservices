package com.ticketflow.aiassistantservice.telegram;

import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class TelegramController {

    private final TelegramWebhook webhook;

    public TelegramController(TelegramWebhook webhook) {
        this.webhook = webhook;
    }

    // Lecture bornée du corps : on ne lit jamais plus de MAX_BODY + 1 octets
    @PostMapping("/webhooks/telegram")
    public ResponseEntity<Object> receive(
            HttpServletRequest request,
            @RequestHeader(value = "X-Telegram-Bot-Api-Secret-Token", required = false) String secret)
            throws IOException {
        byte[] body = request.getInputStream().readNBytes(TelegramWebhook.MAX_BODY + 1);
        return webhook.handle(body, secret);
    }
}