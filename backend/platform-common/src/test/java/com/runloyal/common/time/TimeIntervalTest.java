package com.runloyal.common.time;

import com.runloyal.common.exception.ValidationException;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TimeIntervalTest {

    @Test
    void touchingBoundariesDoNotOverlap() {
        TimeInterval first = new TimeInterval(
                Instant.parse("2026-12-21T10:00:00Z"),
                Instant.parse("2026-12-21T10:30:00Z")
        );
        TimeInterval second = new TimeInterval(
                Instant.parse("2026-12-21T10:30:00Z"),
                Instant.parse("2026-12-21T11:00:00Z")
        );

        assertThat(first.overlaps(second)).isFalse();
        assertThat(second.overlaps(first)).isFalse();
    }

    @Test
    void intersectingIntervalsOverlap() {
        TimeInterval first = new TimeInterval(
                Instant.parse("2026-12-21T10:00:00Z"),
                Instant.parse("2026-12-21T11:00:00Z")
        );
        TimeInterval second = new TimeInterval(
                Instant.parse("2026-12-21T10:30:00Z"),
                Instant.parse("2026-12-21T11:30:00Z")
        );

        assertThat(first.overlaps(second)).isTrue();
        assertThat(second.overlaps(first)).isTrue();
    }

    @Test
    void rejectsStartEqualOrAfterEnd() {
        Instant t = Instant.parse("2026-12-21T10:00:00Z");
        assertThatThrownBy(() -> new TimeInterval(t, t))
                .isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> new TimeInterval(t.plusSeconds(60), t))
                .isInstanceOf(ValidationException.class);
    }
}
