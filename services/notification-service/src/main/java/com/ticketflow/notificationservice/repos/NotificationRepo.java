package com.ticketflow.notificationservice.repos;

import com.ticketflow.notificationservice.entities.Notification;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface NotificationRepo extends JpaRepository<Notification, Long> {

    boolean existsByEventId(String eventId);

    List<Notification> findTop100ByOwnerIdOrderByCreatedAtDesc(String ownerId);

    Optional<Notification> findByIdAndOwnerId(Long id, String ownerId);
}