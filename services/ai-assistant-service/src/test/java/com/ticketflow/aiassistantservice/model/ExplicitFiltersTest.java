package com.ticketflow.aiassistantservice.model;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class ExplicitFiltersTest {

    private final LocalAssistantModel model = new LocalAssistantModel("http://localhost:4200");

    @Test
    void readsCityCategoryAndFreeFromTheMessage() {
        assertThat(model.explicitFilters("concerts gratuits à Casablanca"))
                .containsEntry("city", "Casablanca").containsEntry("category", "Musique")
                .containsEntry("maxPrice", 0);
    }

    @Test
    void readsAMaximumPriceAndACategory() {
        assertThat(model.explicitFilters("sport moins de 100 MAD"))
                .containsEntry("category", "Sport").containsEntry("maxPrice", 100);
    }

    @Test
    void readsADateLimit() {
        assertThat(model.explicitFilters("événements à Rabat avant 2027-08-01"))
                .containsEntry("city", "Rabat").containsEntry("dateTo", "2027-08-01");
    }

    @Test
    void aMessageWithoutConstraintsGivesNothingToEnforce() {
        assertThat(model.explicitFilters("bonjour")).isEmpty();
        assertThat(model.explicitFilters("quels événements ?")).isEmpty();
    }
}