package com.example.messageworkflow;

import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.time.DayOfWeek;
import java.time.OffsetDateTime;
import java.time.ZonedDateTime;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Time periods for filtering messages by their "timestamp" column.
 * Calendar periods (today, yesterday, this week) use this computer's time zone.
 */
enum Period {
    LAST_HOUR("last-hour", "Last hour"),
    LAST_4_HOURS("last-4-hours", "Last 4 hours"),
    LAST_8_HOURS("last-8-hours", "Last 8 hours"),
    TODAY("today", "Today (from midnight)"),
    YESTERDAY("yesterday", "Yesterday (24 hours)"),
    THIS_WEEK("this-week", "This week (from Monday midnight)"),
    ALL("all", "All");

    final String id;
    final String label;

    Period(String id, String label) {
        this.id = id;
        this.label = label;
    }

    /** Unknown or missing ids mean "all". */
    static Period fromId(String id) {
        return Arrays.stream(values()).filter(p -> p.id.equals(id)).findFirst().orElse(ALL);
    }

    /** Start (inclusive) and end (exclusive) of the period; null means unbounded. */
    record Range(OffsetDateTime from, OffsetDateTime to) {

        String whereClause() {
            List<String> conditions = new ArrayList<>();
            if (from != null) {
                conditions.add("\"timestamp\" >= ?");
            }
            if (to != null) {
                conditions.add("\"timestamp\" < ?");
            }
            return conditions.isEmpty() ? "" : " WHERE " + String.join(" AND ", conditions);
        }

        void bind(PreparedStatement ps) throws SQLException {
            int i = 1;
            if (from != null) {
                ps.setObject(i++, from);
            }
            if (to != null) {
                ps.setObject(i, to);
            }
        }
    }

    static final Range UNBOUNDED = new Range(null, null);

    Range range(ZonedDateTime now) {
        ZonedDateTime midnight = now.toLocalDate().atStartOfDay(now.getZone());
        return switch (this) {
            case LAST_HOUR -> since(now.minusHours(1));
            case LAST_4_HOURS -> since(now.minusHours(4));
            case LAST_8_HOURS -> since(now.minusHours(8));
            case TODAY -> since(midnight);
            case YESTERDAY -> new Range(
                    now.toLocalDate().minusDays(1).atStartOfDay(now.getZone()).toOffsetDateTime(),
                    midnight.toOffsetDateTime());
            case THIS_WEEK -> since(now.toLocalDate()
                    .with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                    .atStartOfDay(now.getZone()));
            case ALL -> UNBOUNDED;
        };
    }

    private static Range since(ZonedDateTime from) {
        return new Range(from.toOffsetDateTime(), null);
    }
}
