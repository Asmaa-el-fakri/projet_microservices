package com.ticketflow.bookingservice.clients;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;

@FeignClient(name = "payment-service")
public interface PaymentClient {

    // Le jeton du client est passe en parametre : le circuit breaker execute l'appel
    // dans un autre thread, ou le contexte de securite n'existe pas.
    @PostMapping("/api/payments")
    PaymentView create(@RequestHeader("Authorization") String authorization,
                       @RequestBody PaymentCreateRequest request);

    @PostMapping("/api/payments/{id}/cancel")
    PaymentView cancel(@RequestHeader("Authorization") String authorization,
                       @PathVariable("id") Long id);
}