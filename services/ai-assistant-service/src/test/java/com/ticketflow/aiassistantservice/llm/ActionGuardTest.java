package com.ticketflow.aiassistantservice.llm;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class ActionGuardTest {

    @Test
    void aVerbToBookPayOrCancelIsAnAction() {
        assertThat(ActionGuard.requestsAction("Je veux réserver 2 places")).isTrue();
        assertThat(ActionGuard.requestsAction("réserve-moi deux billets")).isTrue();
        assertThat(ActionGuard.requestsAction("Je veux payer")).isTrue();
        assertThat(ActionGuard.requestsAction("annule ma commande")).isTrue();
        assertThat(ActionGuard.requestsAction("I want to book tickets")).isTrue();
        assertThat(ActionGuard.requestsAction("please cancel it")).isTrue();
        assertThat(ActionGuard.requestsAction("rembourse-moi")).isTrue();
    }

    @Test
    void nounsAreNotActions() {
        assertThat(ActionGuard.requestsAction("Montre mes réservations")).isFalse();
        assertThat(ActionGuard.requestsAction("show my bookings")).isFalse();
        assertThat(ActionGuard.requestsAction("mes billets")).isFalse();
        assertThat(ActionGuard.requestsAction("événements payants")).isFalse();
    }

    @Test
    void aSearchIsNotAnAction() {
        assertThat(ActionGuard.requestsAction("événements gratuits à Rabat")).isFalse();
    }

    @Test
    void aBlankMessageIsNotAnAction() {
        assertThat(ActionGuard.requestsAction("")).isFalse();
        assertThat(ActionGuard.requestsAction(null)).isFalse();
    }
}