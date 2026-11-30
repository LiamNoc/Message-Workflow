package com.example.messageworkflow;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.function.ToLongFunction;

/**
 * A snapshot of message_workflow statistics, split by message type:
 *   AO = application originated (received from an application)
 *   MO = mobile originated
 */
record Stats(Counts ao, Counts mo, OffsetDateTime firstAt, OffsetDateTime lastAt) {

    record Counts(long total, long enroute, long pending, long successful, long failed) {
        static final Counts EMPTY = new Counts(0, 0, 0, 0, 0);

        Counts plus(Counts o) {
            return new Counts(total + o.total, enroute + o.enroute, pending + o.pending,
                    successful + o.successful, failed + o.failed);
        }

        static double percent(long count, long total) {
            return total == 0 ? 0 : 100.0 * count / total;
        }
    }

    record Metric(String key, String label, ToLongFunction<Counts> value) {
    }

    static final List<Metric> METRICS = List.of(
            new Metric("total", "Total messages", Counts::total),
            new Metric("enroute", "Enroute", Counts::enroute),
            new Metric("pending", "Pending report (P)", Counts::pending),
            new Metric("successful", "Successful delivery (S)", Counts::successful),
            new Metric("failed", "Failed delivery (F)", Counts::failed)
    );

    private static final String STATS_SQL = """
            SELECT type,
                   count(*)                                     AS total,
                   count(*) FILTER (WHERE enroute)              AS enroute,
                   count(*) FILTER (WHERE report_status = 'P')  AS pending,
                   count(*) FILTER (WHERE report_status = 'S')  AS successful,
                   count(*) FILTER (WHERE report_status = 'F')  AS failed,
                   min("timestamp")                             AS first_at,
                   max("timestamp")                             AS last_at
            FROM message_workflow
            %s
            GROUP BY type
            """;

    Counts all() {
        return ao.plus(mo);
    }

    static Stats load() throws SQLException {
        return load(Period.UNBOUNDED);
    }

    static Stats load(Period.Range range) throws SQLException {
        Counts ao = Counts.EMPTY;
        Counts mo = Counts.EMPTY;
        OffsetDateTime firstAt = null;
        OffsetDateTime lastAt = null;

        try (Connection conn = Db.connect();
             PreparedStatement ps = conn.prepareStatement(STATS_SQL.formatted(range.whereClause()))) {
            range.bind(ps);
            ResultSet rs = ps.executeQuery();

            while (rs.next()) {
                Counts c = new Counts(rs.getLong("total"), rs.getLong("enroute"),
                        rs.getLong("pending"), rs.getLong("successful"), rs.getLong("failed"));
                switch (rs.getString("type").trim()) {
                    case "AO" -> ao = c;
                    case "MO" -> mo = c;
                    default -> { /* the table's CHECK constraint allows only AO and MO */ }
                }
                firstAt = earliest(firstAt, rs.getObject("first_at", OffsetDateTime.class));
                lastAt = latest(lastAt, rs.getObject("last_at", OffsetDateTime.class));
            }
        }
        return new Stats(ao, mo, firstAt, lastAt);
    }

    private static OffsetDateTime earliest(OffsetDateTime a, OffsetDateTime b) {
        return a == null || (b != null && b.isBefore(a)) ? b : a;
    }

    private static OffsetDateTime latest(OffsetDateTime a, OffsetDateTime b) {
        return a == null || (b != null && b.isAfter(a)) ? b : a;
    }
}
