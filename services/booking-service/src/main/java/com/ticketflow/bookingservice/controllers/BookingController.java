package com.ticketflow.bookingservice.controllers;

import com.ticketflow.bookingservice.dto.BookingRequest;
import com.ticketflow.bookingservice.dto.BookingResponse;
import com.ticketflow.bookingservice.service.BookingCancellationService;
import com.ticketflow.bookingservice.service.BookingService;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
@RequestMapping("/api/bookings")
public class BookingController {

    private final BookingService service;
    private final BookingCancellationService cancellationService;

    public BookingController(BookingService service, BookingCancellationService cancellationService) {
        this.service = service;
        this.cancellationService = cancellationService;
    }

    @PostMapping
    @PreAuthorize("hasRole('CLIENT')")
    ResponseEntity<BookingResponse> create(
            @Valid @RequestBody BookingRequest request,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @AuthenticationPrincipal Jwt jwt) {
        BookingResponse created = BookingResponse.from(service.create(request, jwt, idempotencyKey));
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}").buildAndExpand(created.id()).toUri();
        return ResponseEntity.created(location).body(created);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasRole('CLIENT')")
    BookingResponse get(@PathVariable Long id, @AuthenticationPrincipal Jwt jwt) {
        return BookingResponse.from(service.get(id, jwt.getSubject()));
    }

    // Annulation d'une reservation en attente de paiement : l'identite vient du jeton
    @PostMapping("/{id}/cancel")
    @PreAuthorize("hasRole('CLIENT')")
    BookingResponse cancel(@PathVariable Long id, @AuthenticationPrincipal Jwt jwt) {
        return BookingResponse.from(cancellationService.cancel(id, jwt));
    }

    // L'identite vient du jeton : plus de parametre customerId
    @GetMapping
    @PreAuthorize("hasRole('CLIENT')")
    List<BookingResponse> mine(@AuthenticationPrincipal Jwt jwt) {
        return service.listMine(jwt.getSubject()).stream().map(BookingResponse::from).toList();
    }
}