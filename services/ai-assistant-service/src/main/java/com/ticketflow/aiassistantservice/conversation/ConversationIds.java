package com.ticketflow.aiassistantservice.conversation;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

// Identifiant opaque de conversation : une empreinte, jamais l'identifiant brut du canal.
public final class ConversationIds {

    private ConversationIds() {
    }

    public static String of(String channel, String rawId) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest((channel + ":" + rawId).getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}