package com.runloyal.common.time;

import com.runloyal.common.exception.ValidationException;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;

/**
 * Immutable half-open time interval [start, end) where start &lt; end.
 * Touching boundaries (e.g., [10:00, 10:30) and [10:30, 11:00)) do NOT overlap.
 */
public record TimeInterval(Instant start, Instant end) {

    public TimeInterval {
        Objects.requireNonNull(start, "start must not be null");
        Objects.requireNonNull(end, "end must not be null");
        if (!start.isBefore(end)) {
            throw new ValidationException("Interval start must be strictly before end");
        }
    }

    public static TimeInterval ofDurationMinutes(Instant start, int durationMinutes) {
        if (durationMinutes <= 0) {
            throw new ValidationException("Duration minutes must be positive");
        }
        return new TimeInterval(start, start.plus(Duration.ofMinutes(durationMinutes)));
    }

    public boolean overlaps(TimeInterval other) {
        Objects.requireNonNull(other, "other interval must not be null");
        return this.start.isBefore(other.end) && this.end.isAfter(other.start);
    }

    public boolean contains(TimeInterval other) {
        Objects.requireNonNull(other, "other interval must not be null");
        return !other.start.isBefore(this.start) && !other.end.isAfter(this.end);
    }
}
