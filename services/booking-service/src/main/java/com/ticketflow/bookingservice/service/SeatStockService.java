package com.ticketflow.bookingservice.service;

import com.ticketflow.bookingservice.repos.EventStockRepo;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class SeatStockService {

    private static final Logger log = LoggerFactory.getLogger(SeatStockService.class);

    private final EventStockRepo repo;

    public SeatStockService(EventStockRepo repo) {
        this.repo = repo;
    }

    // Retient les places de facon atomique, ou repond 409 s'il n'y en a plus assez.
    public void reserve(Long eventId, int quantity, int capacity) {
        repo.createIfAbsent(eventId);
        if (repo.reserve(eventId, quantity, capacity) == 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Plus assez de places disponibles");
        }
    }

    // Rend les places d'une reservation annulee.
    public void release(Long eventId, int quantity) {
        if (repo.release(eventId, quantity) == 0) {
            log.warn("Aucune place a rendre pour l'evenement {} (quantite {})", eventId, quantity);
        }
    }
}