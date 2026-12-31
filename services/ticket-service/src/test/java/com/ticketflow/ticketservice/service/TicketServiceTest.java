package com.ticketflow.ticketservice.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.ticketflow.ticketservice.entities.Ticket;
import com.ticketflow.ticketservice.entities.TicketStatus;
import com.ticketflow.ticketservice.events.TicketIssuedEvent;
import com.ticketflow.ticketservice.repos.TicketRepo;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

@ExtendWith(MockitoExtension.class)
class TicketServiceTest {

    @Mock
    TicketRepo repo;

    @Mock
    ApplicationEventPublisher events;

    TicketService service;

    @BeforeEach
    void setUp() {
        service = new TicketService(repo, events);
    }

    private static Ticket validTicket() {
        Ticket t = new Ticket(7L, 2L, "user-1", 1, "code-abc");
        ReflectionTestUtils.setField(t, "id", 5L);
        return t;
    }

    @Test
    void issuesOneUniqueTicketPerPlaceAndAnnouncesThem() {
        when(repo.existsByBookingId(7L)).thenReturn(false);
        when(repo.saveAll(anyList())).thenAnswer(inv -> {
            List<Ticket> list = inv.getArgument(0);
            long id = 100;
            for (Ticket t : list) {
                ReflectionTestUtils.setField(t, "id", id++);
            }
            return list;
        });

        List<Ticket> result = service.issueForBooking(7L, 2L, 3, "user-1");

        assertThat(result).hasSize(3);
        assertThat(result).extracting(Ticket::getPlaceNumber).containsExactly(1, 2, 3);
        assertThat(result).extracting(Ticket::getVerificationCode)
                .doesNotHaveDuplicates()
                .allSatisfy(code -> assertThat(code).hasSize(32));
        assertThat(result).extracting(Ticket::getStatus).containsOnly(TicketStatus.VALID);

        ArgumentCaptor<TicketIssuedEvent> event = ArgumentCaptor.forClass(TicketIssuedEvent.class);
        verify(events).publishEvent(event.capture());
        assertThat(event.getValue().bookingId()).isEqualTo(7L);
        assertThat(event.getValue().ownerId()).isEqualTo("user-1");
        assertThat(event.getValue().ticketIds()).containsExactly(100L, 101L, 102L);
    }

    @Test
    void aBookingThatAlreadyHasTicketsProducesNothing() {
        when(repo.existsByBookingId(7L)).thenReturn(true);

        List<Ticket> result = service.issueForBooking(7L, 2L, 3, "user-1");

        assertThat(result).isEmpty();
        verify(repo, never()).saveAll(anyList());
        verifyNoInteractions(events);
    }

    @Test
    void aQuantityOfZeroIsIgnored() {
        assertThat(service.issueForBooking(7L, 2L, 0, "user-1")).isEmpty();

        verifyNoInteractions(repo, events);
    }

    @Test
    void aMissingOwnerIsIgnored() {
        assertThat(service.issueForBooking(7L, 2L, 2, " ")).isEmpty();

        verifyNoInteractions(repo, events);
    }

    @Test
    void theTicketOfAnotherCustomerAnswers404() {
        when(repo.findByIdAndOwnerId(5L, "other")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.get(5L, "other"))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode().value()).isEqualTo(404));
    }

    @Test
    void anUnknownCodeAnswers404() {
        when(repo.findByVerificationCode("nope")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.check("nope"))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode().value()).isEqualTo(404));
    }

    @Test
    void aValidTicketCanBeUsedOnce() {
        Ticket t = validTicket();
        when(repo.findById(5L)).thenReturn(Optional.of(t));

        Ticket result = service.markAsUsed(5L);

        assertThat(result.getStatus()).isEqualTo(TicketStatus.USED);
        verify(repo).save(t);
    }

    @Test
    void aTicketAlreadyUsedAnswers409() {
        Ticket t = validTicket();
        t.use();
        when(repo.findById(5L)).thenReturn(Optional.of(t));

        assertThatThrownBy(() -> service.markAsUsed(5L))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode().value()).isEqualTo(409));
    }
}