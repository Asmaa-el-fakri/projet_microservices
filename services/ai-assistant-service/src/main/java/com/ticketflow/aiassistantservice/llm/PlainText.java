package com.ticketflow.aiassistantservice.llm;

import java.util.regex.Pattern;

// Les petits modèles répondent souvent en Markdown ; la page de l'assistant affiche du texte brut.
public final class PlainText {

    private static final Pattern HEADING = Pattern.compile("(?m)^\\s*#{1,6}\\s*");
    private static final Pattern BULLET = Pattern.compile("(?m)^\\s*[*•]\\s+");
    private static final Pattern BLANK_LINES = Pattern.compile("\\n{3,}");

    private PlainText() {
    }

    public static String clean(String text) {
        if (text == null) {
            return "";
        }
        String t = text.replace("**", "").replace("__", "").replace("`", "");
        t = HEADING.matcher(t).replaceAll("");
        t = BULLET.matcher(t).replaceAll("- ");
        t = BLANK_LINES.matcher(t).replaceAll("\n\n");
        return t.strip();
    }
}