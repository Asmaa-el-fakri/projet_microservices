package com.ticketflow.bookingservice.repos;

import com.ticketflow.bookingservice.entities.EventStock;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public interface EventStockRepo extends JpaRepository<EventStock, Long> {

    // Cree la ligne du compteur si elle n'existe pas (sans erreur si deux clients arrivent ensemble)
    @Transactional
    @Modifying
    @Query(value = "INSERT INTO event_stock (event_id, reserved) VALUES (:eventId, 0) "
            + "ON CONFLICT (event_id) DO NOTHING", nativeQuery = true)
    void createIfAbsent(@Param("eventId") Long eventId);

    // Une seule requete atomique : renvoie 0 si la capacite serait depassee
    @Transactional
    @Modifying
    @Query("update EventStock s set s.reserved = s.reserved + :qty "
            + "where s.eventId = :eventId and s.reserved + :qty <= :capacity")
    int reserve(@Param("eventId") Long eventId, @Param("qty") int qty, @Param("capacity") int capacity);

    @Transactional
    @Modifying
    @Query("update EventStock s set s.reserved = s.reserved - :qty "
            + "where s.eventId = :eventId and s.reserved >= :qty")
    int release(@Param("eventId") Long eventId, @Param("qty") int qty);
}