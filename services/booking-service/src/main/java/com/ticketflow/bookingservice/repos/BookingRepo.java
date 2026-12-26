package com.ticketflow.bookingservice.repos;

import com.ticketflow.bookingservice.entities.Booking;
import com.ticketflow.bookingservice.entities.BookingStatus;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface BookingRepo extends JpaRepository<Booking, Long> {

    Optional<Booking> findByIdAndOwnerId(Long id, String ownerId);

    List<Booking> findByOwnerIdOrderByCreatedAtDesc(String ownerId);

    // Les 100 plus anciennes reservations d'un etat donne, creees avant une date limite
    List<Booking> findTop100ByStatusAndCreatedAtBeforeOrderByCreatedAtAsc(BookingStatus status, Instant cutoff);

    Optional<Booking> findByOwnerIdAndIdempotencyKey(String ownerId, String idempotencyKey);
}