package com.ticketflow.aiassistantservice.llm;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class PlainTextTest {

    @Test
    void removesBoldMarkers() {
        assertThat(PlainText.clean("**Festival Jazz** à Casablanca")).isEqualTo("Festival Jazz à Casablanca");
    }

    @Test
    void turnsStarBulletsIntoDashes() {
        assertThat(PlainText.clean("Voici :\n* Date : 01/07/2027\n* Prix : 150 MAD"))
                .isEqualTo("Voici :\n- Date : 01/07/2027\n- Prix : 150 MAD");
    }

    @Test
    void removesHeadingsAndExtraBlankLines() {
        assertThat(PlainText.clean("## Résultats\n\n\n\nVoilà")).isEqualTo("Résultats\n\nVoilà");
    }

    @Test
    void keepsPlainTextAndHandlesNull() {
        assertThat(PlainText.clean("1. Festival Jazz - 150 MAD")).isEqualTo("1. Festival Jazz - 150 MAD");
        assertThat(PlainText.clean(null)).isEmpty();
    }
}