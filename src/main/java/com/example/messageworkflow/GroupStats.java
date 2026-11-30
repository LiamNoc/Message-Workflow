package com.example.messageworkflow;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Message counts grouped by one or more columns of message_workflow.
 * Only the fixed groupings below can be queried, so no user input reaches the SQL.
 */
final class GroupStats {

    enum Grouping {
        OPERATOR("operator", List.of("Mobile operator"), List.of("mobile_operator")),
        CUSTOMER("customer", List.of("Customer"), List.of("source")),
        CUSTOMER_OPERATOR("customer-operator", List.of("Customer", "Mobile operator"),
                List.of("source", "mobile_operator"));

        final String id;
        final List<String> labels;
        final List<String> columns;

        Grouping(String id, List<String> labels, List<String> columns) {
            this.id = id;
            this.labels = labels;
            this.columns = columns;
        }

        static Grouping fromId(String id) {
            return Arrays.stream(values()).filter(g -> g.id.equals(id)).findFirst().orElse(null);
        }
    }

    record Row(List<String> keys, long total, long ao, long mo, long enroute,
               long pending, long successful, long failed) {
    }

    private GroupStats() {
    }

    static List<Row> load(Grouping grouping, Period.Range range) throws SQLException {
        int keyCount = grouping.columns.size();
        String keySelect = grouping.columns.stream()
                .map(c -> "COALESCE(" + c + ", '(none)')")
                .collect(Collectors.joining(", "));
        String groupBy = java.util.stream.IntStream.rangeClosed(1, keyCount)
                .mapToObj(Integer::toString)
                .collect(Collectors.joining(", "));

        String sql = "SELECT " + keySelect + ","
                + " count(*) AS total,"
                + " count(*) FILTER (WHERE type = 'AO') AS ao,"
                + " count(*) FILTER (WHERE type = 'MO') AS mo,"
                + " count(*) FILTER (WHERE enroute) AS enroute,"
                + " count(*) FILTER (WHERE report_status = 'P') AS pending,"
                + " count(*) FILTER (WHERE report_status = 'S') AS successful,"
                + " count(*) FILTER (WHERE report_status = 'F') AS failed"
                + " FROM message_workflow"
                + range.whereClause()
                + " GROUP BY " + groupBy
                + " ORDER BY total DESC, " + groupBy;

        List<Row> rows = new ArrayList<>();
        try (Connection conn = Db.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            range.bind(ps);
            ResultSet rs = ps.executeQuery();
            while (rs.next()) {
                List<String> keys = new ArrayList<>(keyCount);
                for (int i = 1; i <= keyCount; i++) {
                    keys.add(rs.getString(i));
                }
                rows.add(new Row(keys, rs.getLong("total"), rs.getLong("ao"), rs.getLong("mo"),
                        rs.getLong("enroute"), rs.getLong("pending"), rs.getLong("successful"),
                        rs.getLong("failed")));
            }
        }
        return rows;
    }
}
