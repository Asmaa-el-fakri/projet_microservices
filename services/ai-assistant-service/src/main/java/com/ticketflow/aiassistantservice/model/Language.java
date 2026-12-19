package com.ticketflow.aiassistantservice.model;

import java.util.Set;

// Langue de la réponse : celle de l'échange (français par défaut, anglais si le message est en anglais).
public enum Language {
    FR, EN;

    private static final Set<String> EN_WORDS = Set.of("the", "what", "whats", "show", "find", "search", "events",
            "event", "free", "where", "when", "hello", "hi", "please", "tonight", "tomorrow", "music", "under",
            "over", "cheap", "price", "tickets", "ticket", "book", "pay", "cancel", "my", "help", "about",
            "details", "detail", "first", "second", "third", "last", "in", "at", "is", "are", "there", "any",
            "next", "upcoming", "list", "me", "you", "can", "do", "to");
    private static final Set<String> FR_WORDS = Set.of("le", "la", "les", "des", "un", "une", "quels", "quel",
            "quelle", "quelles", "est", "sont", "pour", "dans", "moins", "plus", "gratuit", "gratuits",
            "evenement", "evenements", "bonjour", "salut", "aide", "montre", "cherche", "je", "tu", "il", "y", "a",
            "ou", "et", "de", "du", "ce", "cette", "mes", "mon", "ma", "que", "qui", "avec", "sur", "au", "aux");

    public static Language detect(String message) {
        int en = 0;
        int fr = 0;
        for (String w : Text.words(message)) {
            if (EN_WORDS.contains(w)) {
                en++;
            }
            if (FR_WORDS.contains(w)) {
                fr++;
            }
        }
        return en > fr ? EN : FR;
    }

    public String pick(String fr, String en) {
        return this == FR ? fr : en;
    }
}