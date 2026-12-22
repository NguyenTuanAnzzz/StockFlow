package com.stockflow.common.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

/** T015: "hôm nay" tính theo giờ Việt Nam, dù server chạy giờ UTC (FR-009, research R11). */
class BusinessTimeTest {

    private static LocalDate todayAt(String instant) {
        return BusinessTime.today(Clock.fixed(Instant.parse(instant), ZoneOffset.UTC));
    }

    @Test
    void theDayChangesAtMidnightInVietnam() {
        assertThat(todayAt("2026-12-21T16:59:59Z")).isEqualTo(LocalDate.of(2026, 12, 21));
        assertThat(todayAt("2026-12-21T17:00:00Z")).isEqualTo(LocalDate.of(2026, 12, 22));
        assertThat(todayAt("2026-12-21T23:30:00Z")).isEqualTo(LocalDate.of(2026, 12, 22));
    }
}
