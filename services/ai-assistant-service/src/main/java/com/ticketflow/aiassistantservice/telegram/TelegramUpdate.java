package com.ticketflow.aiassistantservice.telegram;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

// Seuls les champs utiles d'une « update » Telegram sont lus ; le reste est ignoré.
@JsonIgnoreProperties(ignoreUnknown = true)
public record TelegramUpdate(@JsonProperty("update_id") Long updateId, TelegramMessage message) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record TelegramMessage(Chat chat, String text, From from) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Chat(Long id, String type) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record From(@JsonProperty("is_bot") Boolean isBot) {
    }
}