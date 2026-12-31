package com.ticketflow.notificationservice.controllers;

import com.ticketflow.notificationservice.dto.NotificationResponse;
import com.ticketflow.notificationservice.service.NotificationService;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/notifications")
public class NotificationController {

    private final NotificationService service;

    public NotificationController(NotificationService service) {
        this.service = service;
    }

    // L'identite vient du jeton : un client ne voit que ses notifications
    @GetMapping
    @PreAuthorize("hasRole('CLIENT')")
    List<NotificationResponse> mine(@AuthenticationPrincipal Jwt jwt) {
        return service.mine(jwt.getSubject()).stream().map(NotificationResponse::from).toList();
    }

    @PostMapping("/{id}/read")
    @PreAuthorize("hasRole('CLIENT')")
    NotificationResponse markRead(@PathVariable Long id, @AuthenticationPrincipal Jwt jwt) {
        return NotificationResponse.from(service.markRead(id, jwt.getSubject()));
    }
}