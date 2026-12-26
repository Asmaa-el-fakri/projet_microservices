package com.ticketflow.aiassistantservice.telegram;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class UpdateDeduplicatorTest {

    @Test
    void anUpdateIsNewOnlyTheFirstTime() {
        UpdateDeduplicator d = new UpdateDeduplicator(100);

        assertThat(d.firstTime(1)).isTrue();
        assertThat(d.firstTime(1)).isFalse();
        assertThat(d.firstTime(2)).isTrue();
    }

    @Test
    void theOldestIdentifierIsForgottenBeyondTheLimit() {
        UpdateDeduplicator d = new UpdateDeduplicator(2);
        d.firstTime(1);
        d.firstTime(2);
        d.firstTime(3);

        assertThat(d.firstTime(1)).isTrue();
    }
}