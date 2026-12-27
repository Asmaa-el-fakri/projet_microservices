package com.ticketflow.notificationservice.service;

import java.math.BigDecimal;
import java.util.Map;
import java.util.Optional;

// Texte de chaque notification, en francais. Un type inconnu ne produit rien.
public final class NotificationTemplates {

    public record Content(String title, String message) {
    }

    private NotificationTemplates() {
    }

    public static Optional<Content> render(String eventType, Map<String, Object> data) {
        if (eventType == null || data == null) {
            return Optional.empty();
        }
        String ref = data.get("bookingId") == null ? "" : " n° " + data.get("bookingId");
        return switch (eventType) {
            case "BookingCreated" -> Optional.of(new Content("Réservation enregistrée",
                    "Ta réservation" + ref + " (" + data.get("quantity") + " place(s), "
                            + money(data.get("totalPrice")) + " " + text(data.get("currency"))
                            + ") attend ton paiement. Sans paiement, elle expire au bout de 15 minutes."));
            case "BookingConfirmed" -> Optional.of(new Content("Réservation confirmée",
                    "Ta réservation" + ref + " est confirmée (" + data.get("quantity")
                            + " place(s)). Tes billets arrivent dans quelques secondes."));
            case "BookingCancelled" -> Optional.of(new Content("Réservation annulée",
                    "Ta réservation" + ref + " a été annulée" + cancelReason(text(data.get("reason"))) + "."));
            case "PaymentSucceeded" -> Optional.of(new Content("Paiement reçu",
                    "Le paiement de " + money(data.get("amount")) + " " + text(data.get("currency"))
                            + " pour la réservation" + ref + " est confirmé."));
            case "PaymentFailed" -> "CANCELLED".equals(text(data.get("reason")))
                    ? Optional.of(new Content("Paiement annulé",
                    "Le paiement de la réservation" + ref + " a été annulé."))
                    : Optional.of(new Content("Paiement refusé",
                    "Le paiement de la réservation" + ref + " n'a pas abouti."));
            case "TicketIssued" -> Optional.of(new Content("Billets disponibles",
                    data.get("quantity") + " billet(s) sont disponibles pour la réservation" + ref
                            + ". Retrouve-les dans « Mes billets »."));
            case "PaymentRefunded" -> Optional.of(new Content("Remboursement effectué",
                    "Le paiement de " + money(data.get("amount")) + " " + text(data.get("currency"))
                            + " pour la réservation" + ref + " a été remboursé."));
            default -> Optional.empty();
        };
    }

    private static String cancelReason(String reason) {
        return switch (reason) {
            case "PAYMENT_FAILED" -> " : le paiement n'a pas abouti";
            case "EXPIRED" -> " : le délai de paiement est dépassé";
            case "CUSTOMER" -> " à ta demande";
            default -> "";
        };
    }

    private static String text(Object value) {
        return value == null ? "" : String.valueOf(value);
    }

    // 150.0 devient "150", 45.99 reste "45.99"
    private static String money(Object value) {
        if (value == null) {
            return "";
        }
        try {
            return new BigDecimal(String.valueOf(value)).stripTrailingZeros().toPlainString();
        } catch (NumberFormatException e) {
            return String.valueOf(value);
        }
    }
}