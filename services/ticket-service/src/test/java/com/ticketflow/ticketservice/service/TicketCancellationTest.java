package com.ticketflow.ticketservice.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.ticketflow.ticketservice.entities.Ticket;
import com.ticketflow.ticketservice.entities.TicketStatus;
import com.ticketflow.ticketservice.repos.TicketRepo;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

@ExtendWith(MockitoExtension.class)
class TicketCancellationTest {

    @Mock
    TicketRepo repo;

    @Mock
    ApplicationEventPublisher events;

    TicketService service;

    @BeforeEach
    void setUp() {
        service = new TicketService(repo, events);
    }

    private static Ticket ticket(int place) {
        return new Ticket(7L, 2L, "user-1", place, "code-" + place);
    }

    @Test
    void onlyTheValidTicketsAreCancelledAndAUsedOneIsKept() {
        Ticket valid = ticket(1);
        Ticket used = ticket(2);
        used.use();
        when(repo.findByBookingId(7L)).thenReturn(List.of(valid, used));

        int cancelled = service.cancelForBooking(7L);

        assertThat(cancelled).isEqualTo(1);
        assertThat(valid.getStatus()).isEqualTo(TicketStatus.CANCELLED);
        assertThat(used.getStatus()).isEqualTo(TicketStatus.USED);
        verify(repo).save(valid);
        verify(repo, never()).save(used);
    }

    @Test
    void aBookingWithoutTicketsIsIgnored() {
        when(repo.findByBookingId(7L)).thenReturn(List.of());

        assertThat(service.cancelForBooking(7L)).isZero();

        verify(repo, never()).save(any());
    }

    @Test
    void aSecondCancellationChangesNothing() {
        Ticket alreadyCancelled = ticket(1);
        alreadyCancelled.cancel();
        when(repo.findByBookingId(7L)).thenReturn(List.of(alreadyCancelled));

        assertThat(service.cancelForBooking(7L)).isZero();

        verify(repo, never()).save(any());
    }
}