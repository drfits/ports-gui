package com.drfits.ports.portsgui.core;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GuardAgeTest {

    private static final Instant NOW = Instant.parse("2026-11-26T12:00:00Z");
    private static final Messages MESSAGES = Messages.english();

    @Test
    void justNowCoversTheFirstMinute() {
        GuardAge age = GuardAge.of(NOW.minusSeconds(5), NOW).orElseThrow();

        assertEquals(GuardAge.Bucket.JUST_NOW, age.bucket());
        assertEquals(0, age.amount());
        assertFalse(age.stale());
        assertEquals("just now", age.render(MESSAGES));
    }

    @Test
    void relativeBucketsUseMinutesAndHours() {
        GuardAge minutes = GuardAge.of(NOW.minusSeconds(90), NOW).orElseThrow();
        GuardAge hours = GuardAge.of(NOW.minus(Duration.ofHours(2)).minusSeconds(5), NOW)
                .orElseThrow();

        assertEquals(GuardAge.Bucket.MINUTES, minutes.bucket());
        assertEquals(1, minutes.amount());
        assertEquals("1 min ago", minutes.render(MESSAGES));
        assertEquals(GuardAge.Bucket.HOURS, hours.bucket());
        assertEquals(2, hours.amount());
        assertEquals("2 h ago", hours.render(MESSAGES));
        assertFalse(hours.stale());
    }

    @Test
    void exactlyTwentyFourHoursIsStaleAndReadsInDays() {
        GuardAge age = GuardAge.of(NOW.minus(GuardAge.STALE_AFTER), NOW).orElseThrow();

        assertEquals(GuardAge.Bucket.DAYS, age.bucket());
        assertEquals(1, age.amount());
        assertTrue(age.stale());
        assertEquals("1 d ago (stale)", age.render(MESSAGES));
    }

    @Test
    void oneSecondBeforeTheThresholdIsStillFresh() {
        GuardAge age = GuardAge.of(NOW.minus(GuardAge.STALE_AFTER).plusSeconds(1), NOW)
                .orElseThrow();

        assertEquals(GuardAge.Bucket.HOURS, age.bucket());
        assertFalse(age.stale());
    }

    @Test
    void plainRenderingNeverAppendsTheStaleMarker() {
        GuardAge age = GuardAge.of(NOW.minus(Duration.ofDays(2)), NOW).orElseThrow();

        assertTrue(age.stale());
        assertEquals("2 d ago (stale)", age.render(MESSAGES));
        assertEquals("2 d ago", age.renderPlain(MESSAGES));
        assertEquals("2 d ago", age.render(MESSAGES, false));
    }

    @Test
    void futureTimestampClampsToJustNow() {
        GuardAge age = GuardAge.of(NOW.plus(Duration.ofMinutes(5)), NOW).orElseThrow();

        assertEquals(GuardAge.Bucket.JUST_NOW, age.bucket());
        assertEquals(0, age.amount());
        assertFalse(age.stale());
    }

    @Test
    void neverRanHasNoAge() {
        assertEquals(Optional.empty(), GuardAge.of(null, NOW));
    }
}
