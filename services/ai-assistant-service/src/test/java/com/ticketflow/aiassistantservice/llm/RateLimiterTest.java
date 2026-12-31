package com.ticketflow.aiassistantservice.llm;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

class RateLimiterTest {

    static class TestClock extends Clock {
        Instant now = Instant.parse("2026-12-28T10:00:00Z");

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }

    @Test
    void allowsUpToTheLimitThenBlocks() {
        RateLimiter limiter = new RateLimiter(2, Duration.ofMinutes(1), new TestClock());

        assertThat(limiter.tryAcquire("c1")).isTrue();
        assertThat(limiter.tryAcquire("c1")).isTrue();
        assertThat(limiter.tryAcquire("c1")).isFalse();
    }

    @Test
    void theWindowSlides() {
        TestClock clock = new TestClock();
        RateLimiter limiter = new RateLimiter(1, Duration.ofMinutes(1), clock);
        assertThat(limiter.tryAcquire("c1")).isTrue();
        assertThat(limiter.tryAcquire("c1")).isFalse();

        clock.now = clock.now.plusSeconds(61);

        assertThat(limiter.tryAcquire("c1")).isTrue();
    }

    @Test
    void eachConversationHasItsOwnQuota() {
        RateLimiter limiter = new RateLimiter(1, Duration.ofMinutes(1), new TestClock());

        assertThat(limiter.tryAcquire("c1")).isTrue();
        assertThat(limiter.tryAcquire("c2")).isTrue();
        assertThat(limiter.tryAcquire("c1")).isFalse();
    }

    @Test
    void aLimitOfZeroMeansUnlimited() {
        RateLimiter limiter = RateLimiter.unlimited();

        for (int i = 0; i < 1000; i++) {
            assertThat(limiter.tryAcquire("c1")).isTrue();
        }
    }
}