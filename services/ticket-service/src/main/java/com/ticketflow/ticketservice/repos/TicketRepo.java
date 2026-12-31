package com.ticketflow.ticketservice.repos;

import com.ticketflow.ticketservice.entities.Ticket;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface TicketRepo extends JpaRepository<Ticket, Long> {

    boolean existsByBookingId(Long bookingId);

    List<Ticket> findByBookingId(Long bookingId);

    List<Ticket> findByOwnerIdOrderByIssuedAtDesc(String ownerId);

    List<Ticket> findByBookingIdAndOwnerIdOrderByPlaceNumberAsc(Long bookingId, String ownerId);

    Optional<Ticket> findByIdAndOwnerId(Long id, String ownerId);

    Optional<Ticket> findByVerificationCode(String verificationCode);
}