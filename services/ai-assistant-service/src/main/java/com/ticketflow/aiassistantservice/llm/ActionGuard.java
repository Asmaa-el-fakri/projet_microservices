package com.ticketflow.aiassistantservice.llm;

import com.ticketflow.aiassistantservice.model.Text;
import java.util.Set;

// FR-018 : une demande d'action (réserver, payer, annuler, rembourser) ne passe jamais par le modèle de langage :
// elle reçoit le refus fixe des règles. Seuls les verbes comptent, pas les noms ("mes réservations", "my bookings").
public final class ActionGuard {

    private static final Set<String> ACTION_WORDS = Set.of(
            "reserver", "reserve", "reservez", "reservons", "book", "buy", "achete", "acheter", "achetez",
            "annuler", "annule", "annulez", "cancel", "rembourser", "rembourse", "remboursez", "refund",
            "payer", "paye", "payez", "payons", "pay", "paying");

    private ActionGuard() {
    }

    public static boolean requestsAction(String message) {
        for (String word : Text.words(message)) {
            if (ACTION_WORDS.contains(word)) {
                return true;
            }
        }
        return false;
    }
}