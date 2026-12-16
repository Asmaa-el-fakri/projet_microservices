package com.ticketflow.notificationservice.service;

import com.ticketflow.notificationservice.entities.Notification;
import com.ticketflow.notificationservice.events.EventEnvelope;
import com.ticketflow.notificationservice.repos.NotificationRepo;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class NotificationService {

    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);

    private final NotificationRepo repo;

    public NotificationService(NotificationRepo repo) {
        this.repo = repo;
    }

    // Idempotent : un evenement deja traite (meme eventId), ou d'un type qui ne notifie pas, ne cree rien.
    // Une enveloppe qui viole le contrat leve InvalidEventException : le message part dans le DLT.
    @Transactional
    public Optional<Notification> ingest(EventEnvelope e) {
        if (e == null || isBlank(e.eventId()) || e.eventId().length() > 64) {
            throw new InvalidEventException("eventId manquant ou trop long");
        }
        if (isBlank(e.eventType()) || e.eventType().length() > 50) {
            throw new InvalidEventException("eventType manquant ou trop long");
        }
        if (e.data() == null) {
            throw new InvalidEventException("data manquant");
        }
        Optional<NotificationTemplates.Content> content = NotificationTemplates.render(e.eventType(), e.data());
        if (content.isEmpty()) {
            log.info("Evenement {} ignore : type sans notification", e.eventType());
            return Optional.empty();
        }
        Object customerRef = e.data().get("customerRef");
        if (!(customerRef instanceof String owner) || isBlank(owner) || owner.length() > 100) {
            throw new InvalidEventException("customerRef manquant pour " + e.eventType());
        }
        if (repo.existsByEventId(e.eventId())) {
            log.info("Evenement {} deja notifie : message ignore", e.eventId());
            return Optional.empty();
        }
        Notification saved = repo.save(new Notification(e.eventId(), e.eventType(), owner,
                bookingIdOf(e.data()), content.get().title(), content.get().message()));
        log.info("Notification {} creee ({})", saved.getId(), e.eventType());
        return Optional.of(saved);
    }

    @Transactional(readOnly = true)
    public List<Notification> mine(String ownerId) {
        return repo.findTop100ByOwnerIdOrderByCreatedAtDesc(ownerId);
    }

    // Une notification d'un autre client repond 404, comme si elle n'existait pas
    @Transactional
    public Notification markRead(Long id, String ownerId) {
        Notification n = repo.findByIdAndOwnerId(id, ownerId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Notification introuvable"));
        n.markRead();
        return n;
    }

    private static Long bookingIdOf(Map<String, Object> data) {
        return data.get("bookingId") instanceof Number n ? n.longValue() : null;
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }
}