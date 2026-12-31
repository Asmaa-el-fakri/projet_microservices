package com.ticketflow.bookingservice.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.ticketflow.bookingservice.repos.EventStockRepo;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.server.ResponseStatusException;

@ExtendWith(MockitoExtension.class)
class SeatStockServiceTest {

    @Mock
    EventStockRepo repo;

    SeatStockService service;

    @BeforeEach
    void setUp() {
        service = new SeatStockService(repo);
    }

    @Test
    void reservesSeatsWhenThereIsRoom() {
        when(repo.reserve(5L, 2, 100)).thenReturn(1);

        service.reserve(5L, 2, 100);

        verify(repo).createIfAbsent(5L);
        verify(repo).reserve(5L, 2, 100);
    }

    @Test
    void answers409WhenTheEventIsFull() {
        when(repo.reserve(5L, 2, 100)).thenReturn(0);

        assertThatThrownBy(() -> service.reserve(5L, 2, 100))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode().value()).isEqualTo(409));
    }

    @Test
    void releasesSeats() {
        when(repo.release(5L, 2)).thenReturn(1);

        service.release(5L, 2);

        verify(repo).release(5L, 2);
    }
}