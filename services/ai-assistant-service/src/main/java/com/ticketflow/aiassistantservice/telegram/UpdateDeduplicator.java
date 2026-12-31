package com.ticketflow.aiassistantservice.telegram;

import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.Set;

// Telegram renvoie une update tant qu'il n'a pas reçu de 200 : on ne traite chaque update_id qu'une fois.
public class UpdateDeduplicator {

    private final int max;
    private final Set<Long> seen = new LinkedHashSet<>();

    public UpdateDeduplicator(int max) {
        this.max = max;
    }

    // true la première fois, false si l'identifiant a déjà été vu
    public synchronized boolean firstTime(long updateId) {
        if (!seen.add(updateId)) {
            return false;
        }
        if (seen.size() > max) {
            Iterator<Long> oldest = seen.iterator();
            oldest.next();
            oldest.remove();
        }
        return true;
    }
}