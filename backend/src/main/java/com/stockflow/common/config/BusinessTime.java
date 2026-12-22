package com.stockflow.common.config;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;

/** Ngày giờ theo cách người dùng ở Việt Nam hiểu, dù server và database chạy giờ UTC (tính năng 3, research R11). */
public final class BusinessTime {

    public static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private static final DateTimeFormatter DISPLAY = DateTimeFormatter.ofPattern("HH:mm 'ngày' dd/MM/yyyy")
            .withZone(ZONE);

    private BusinessTime() {
    }

    public static LocalDate today(Clock clock) {
        return LocalDate.now(clock.withZone(ZONE));
    }

    /** Cắt tới micro giây như PostgreSQL lưu, để giá trị vừa ghi và giá trị đọc lại giống nhau. */
    public static Instant now(Clock clock) {
        return clock.instant().truncatedTo(ChronoUnit.MICROS);
    }

    public static String display(Instant instant) {
        return DISPLAY.format(instant);
    }
}
