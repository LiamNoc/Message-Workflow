package com.example.messageworkflow;

import java.sql.SQLException;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;

/**
 * Prints message_workflow statistics to the console.
 * Every percentage is relative to the total of its own column.
 * For the browser version, see {@link StatisticsWebApp}.
 */
public class MessageStatistics {

    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    public static void main(String[] args) throws SQLException {
        Stats stats = Stats.load();
        Stats.Counts ao = stats.ao();
        Stats.Counts mo = stats.mo();
        Stats.Counts all = stats.all();

        String rowFormat = "%-26s %18s %18s %18s%n";
        String rule = "-".repeat(26 + 3 * 19);

        System.out.println();
        System.out.println("MESSAGE WORKFLOW STATISTICS");
        if (all.total() == 0) {
            System.out.println("The message_workflow table is empty.");
            return;
        }
        System.out.printf("Messages from %s to %s (UTC)%n",
                DATE_FORMAT.format(stats.firstAt().withOffsetSameInstant(ZoneOffset.UTC)),
                DATE_FORMAT.format(stats.lastAt().withOffsetSameInstant(ZoneOffset.UTC)));
        System.out.println(rule);
        System.out.printf(rowFormat, "", "From application", "From mobile", "All messages");
        System.out.printf(rowFormat, "", "(AO)", "(MO)", "");
        System.out.println(rule);

        for (Stats.Metric m : Stats.METRICS) {
            System.out.printf(rowFormat, m.label(),
                    cell(m.value().applyAsLong(ao), ao.total()),
                    cell(m.value().applyAsLong(mo), mo.total()),
                    cell(m.value().applyAsLong(all), all.total()));
        }
        System.out.println(rule);
        System.out.println("Percentages are of each column's total.");
    }

    private static String cell(long count, long total) {
        return String.format("%,d (%5.1f%%)", count, Stats.Counts.percent(count, total));
    }
}
