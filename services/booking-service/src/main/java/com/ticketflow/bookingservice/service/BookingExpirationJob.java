package com.ticketflow.bookingservice.service;

import com.ticketflow.bookingservice.entities.Booking;
import com.ticketflow.bookingservice.entities.BookingStatus;
import com.ticketflow.bookingservice.repos.BookingRepo;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "ticketflow.bookings.expiration.enabled", havingValue = "true", matchIfMissing = true)
public class BookingExpirationJob {

    private static final Logger log = LoggerFactory.getLogger(BookingExpirationJob.class);

    private final BookingRepo repo;
    private final BookingExpirer expirer;
    private final Duration holdDuration;

    public BookingExpirationJob(BookingRepo repo,
                                BookingExpirer expirer,
                                @Value("${ticketflow.bookings.hold-duration:PT15M}") Duration holdDuration) {
        this.repo = repo;
        this.expirer = expirer;
        this.holdDuration = holdDuration;
    }

    @Scheduled(fixedDelayString = "${ticketflow.bookings.expiration.check-interval:PT30S}")
    public void expireOverdueBookings() {
        Instant cutoff = Instant.now().minus(holdDuration);
        List<Booking> overdue = repo.findTop100ByStatusAndCreatedAtBeforeOrderByCreatedAtAsc(
                BookingStatus.PENDING_PAYMENT, cutoff);
        int expired = 0;
        for (Booking booking : overdue) {
            try {
                if (expirer.expire(booking.getId())) {
                    expired++;
                }
            } catch (RuntimeException e) {
                log.warn("Expiration de la reservation {} impossible, nouvel essai au prochain passage : {}",
                        booking.getId(), e.toString());
            }
        }
        if (expired > 0) {
            log.info("{} reservation(s) expiree(s)", expired);
        }
    }
}