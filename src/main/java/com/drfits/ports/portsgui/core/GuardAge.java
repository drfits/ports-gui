package com.drfits.ports.portsgui.core;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

/**
 * Pure age presentation for the last Guard diagnostic run: bucket, amount, stale flag and the
 * localized text. The timestamp comes from the bounded persisted record; nothing here starts a
 * process, reads a file or touches the FX thread. A future timestamp is clamped to "just now".
 */
public record GuardAge(Bucket bucket, long amount, boolean stale) {

    /** A last run older than this is rendered with the stale style. */
    public static final Duration STALE_AFTER = Duration.ofHours(24);

    public enum Bucket {
        JUST_NOW("guard.age.justNow"),
        MINUTES("guard.age.minutes"),
        HOURS("guard.age.hours"),
        DAYS("guard.age.days");

        private final String messageKey;

        Bucket(String messageKey) {
            this.messageKey = messageKey;
        }

        public String messageKey() {
            return messageKey;
        }
    }

    public GuardAge {
        Objects.requireNonNull(bucket, "bucket");
        amount = Math.max(0, amount);
    }

    /** Empty when no run was ever recorded. */
    public static Optional<GuardAge> of(Instant stamp, Instant now) {
        if (stamp == null) {
            return Optional.empty();
        }
        Instant current = now == null ? Instant.now() : now;
        long seconds = Math.max(0, Duration.between(stamp, current).getSeconds());
        boolean stale = seconds >= STALE_AFTER.getSeconds();
        if (seconds < 60) {
            return Optional.of(new GuardAge(Bucket.JUST_NOW, 0, stale));
        }
        if (seconds < 3_600) {
            return Optional.of(new GuardAge(Bucket.MINUTES, seconds / 60, stale));
        }
        if (seconds < 86_400) {
            return Optional.of(new GuardAge(Bucket.HOURS, seconds / 3_600, stale));
        }
        return Optional.of(new GuardAge(Bucket.DAYS, seconds / 86_400, stale));
    }

    /** Renders the relative label in the current locale, adding the stale marker when stale. */
    public String render(Messages messages) {
        return render(messages, stale);
    }

    /** Renders the relative label, optionally appending the {@code (stale)} marker. */
    public String render(Messages messages, boolean staleMarker) {
        Objects.requireNonNull(messages, "messages");
        String text = bucket == Bucket.JUST_NOW
                ? messages.t(bucket.messageKey())
                : messages.t(bucket.messageKey(), amount);
        return staleMarker ? messages.t("guard.age.stale", text) : text;
    }

    /** Renders the compact relative label without the stale marker (summary and health ages). */
    public String renderPlain(Messages messages) {
        return render(messages, false);
    }
}
