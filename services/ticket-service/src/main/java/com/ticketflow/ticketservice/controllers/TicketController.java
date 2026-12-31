package com.ticketflow.ticketservice.controllers;

import com.ticketflow.ticketservice.dto.TicketCheckResponse;
import com.ticketflow.ticketservice.dto.TicketResponse;
import com.ticketflow.ticketservice.service.TicketService;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/tickets")
public class TicketController {

    private final TicketService service;

    public TicketController(TicketService service) {
        this.service = service;
    }

    // L'identite vient du jeton : un client ne voit que ses billets
    @GetMapping
    @PreAuthorize("hasRole('CLIENT')")
    List<TicketResponse> mine(@AuthenticationPrincipal Jwt jwt) {
        return service.mine(jwt.getSubject()).stream().map(TicketResponse::from).toList();
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasRole('CLIENT')")
    TicketResponse get(@PathVariable Long id, @AuthenticationPrincipal Jwt jwt) {
        return TicketResponse.from(service.get(id, jwt.getSubject()));
    }

    @GetMapping("/booking/{bookingId}")
    @PreAuthorize("hasRole('CLIENT')")
    List<TicketResponse> forBooking(@PathVariable Long bookingId, @AuthenticationPrincipal Jwt jwt) {
        return service.forBooking(bookingId, jwt.getSubject()).stream().map(TicketResponse::from).toList();
    }

    // Controle a l'entree de l'evenement
    @GetMapping("/verify/{code}")
    @PreAuthorize("hasAnyRole('ORGANIZER', 'ADMIN')")
    TicketCheckResponse verify(@PathVariable String code) {
        return TicketCheckResponse.from(service.check(code));
    }

    @PatchMapping("/{id}/use")
    @PreAuthorize("hasAnyRole('ORGANIZER', 'ADMIN')")
    TicketCheckResponse use(@PathVariable Long id) {
        return TicketCheckResponse.from(service.markAsUsed(id));
    }
}