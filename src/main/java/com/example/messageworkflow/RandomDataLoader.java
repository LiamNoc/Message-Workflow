package com.example.messageworkflow;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Types;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Fills the message_workflow table with random messages.
 *
 * Usage: RandomDataLoader [rowCount]   (default 1000)
 *
 * Connection settings: see {@link Db}.
 */
public class RandomDataLoader {

    private static final int BATCH_SIZE = 5_000;
    private static final int PROGRESS_EVERY = 100_000;
    private static final int DAYS_OF_HISTORY = 30;

    private static final String INSERT_SQL = """
            INSERT INTO message_workflow
                (id, "timestamp", type, source, destination, mobile_operator, content,
                 enroute, report_status, report_id, report_content)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """;

    private static final String[] FIRST_NAMES = {
            "Aoife", "Sean", "Niamh", "Conor", "Ciara", "Liam", "Siobhan", "Darragh",
            "Emma", "James", "Sophie", "Jack", "Grace", "Oisin", "Chloe", "Patrick"
    };
    private static final String[] LAST_NAMES = {
            "Murphy", "Kelly", "O'Sullivan", "Walsh", "Smith", "O'Brien", "Byrne",
            "Ryan", "O'Connor", "O'Neill", "Doyle", "McCarthy", "Gallagher", "Kennedy"
    };
    private static final String[] COMPANIES = {
            "Acme Ltd", "Bluebird Retail", "Harbour Bank", "Swift Couriers",
            "Greenfield Clinic", "Northside Pharmacy", "City Taxis", "Pulse Fitness"
    };
    private static final String[] MOBILE_PREFIXES = {"83", "85", "86", "87", "89"};
    private static final String[] MOBILE_OPERATORS = {"Vodafone", "O2", "Tesco Mobile"};

    private static final String[] AO_TEMPLATES = {
            "Your order %d has been dispatched.",
            "Your verification code is %d.",
            "Reminder: your appointment is tomorrow. Reply YES to confirm.",
            "Your parcel %d will be delivered today.",
            "Payment of EUR %d received. Thank you.",
            "Your table booking (ref %d) is confirmed."
    };
    private static final String[] MO_TEMPLATES = {
            "STOP",
            "YES",
            "NO",
            "Please call me back",
            "Can I change my booking to later in the day?",
            "Thanks, received order %d"
    };

    private static final String[] FAILURE_REASONS = {
            "Absent subscriber", "Unknown subscriber", "Handset memory full",
            "Message expired", "Call barred", "Network error"
    };

    public static void main(String[] args) throws SQLException {
        int rowCount = args.length > 0 ? Integer.parseInt(args[0]) : 1000;

        long started = System.currentTimeMillis();

        try (Connection conn = Db.connect("reWriteBatchedInserts=true");
             PreparedStatement ps = conn.prepareStatement(INSERT_SQL)) {

            conn.setAutoCommit(false);

            for (int i = 1; i <= rowCount; i++) {
                bindRandomMessage(ps);
                ps.addBatch();

                if (i % BATCH_SIZE == 0 || i == rowCount) {
                    ps.executeBatch();
                    conn.commit();
                }
                if (i % PROGRESS_EVERY == 0 || i == rowCount) {
                    System.out.printf("Inserted %,d / %,d%n", i, rowCount);
                }
            }
        }

        System.out.printf("Done: %d rows in %d ms%n", rowCount, System.currentTimeMillis() - started);
    }

    private static void bindRandomMessage(PreparedStatement ps) throws SQLException {
        ThreadLocalRandom rnd = ThreadLocalRandom.current();

        boolean applicationOriginated = rnd.nextBoolean();
        String type = applicationOriginated ? "AO" : "MO";

        OffsetDateTime timestamp = OffsetDateTime.now(ZoneOffset.UTC)
                .minusSeconds(rnd.nextLong(DAYS_OF_HISTORY * 24L * 60 * 60));

        String content = applicationOriginated
                ? fill(pick(AO_TEMPLATES))
                : fill(pick(MO_TEMPLATES));

        // Status mix: ~20% pending, ~70% successful, ~10% failed.
        int roll = rnd.nextInt(100);
        String reportStatus = roll < 20 ? "P" : roll < 90 ? "S" : "F";

        // A message with a delivery report must have gone en route.
        // A pending message may or may not have been passed on yet.
        boolean enroute = !reportStatus.equals("P") || rnd.nextBoolean();

        UUID reportId = null;
        String reportContent = null;
        if (reportStatus.equals("S")) {
            reportId = UUID.randomUUID();
            reportContent = "Delivered";
        } else if (reportStatus.equals("F")) {
            reportId = UUID.randomUUID();
            reportContent = "Failed: " + pick(FAILURE_REASONS);
        }

        ps.setObject(1, UUID.randomUUID());
        ps.setObject(2, timestamp);
        ps.setString(3, type);
        ps.setString(4, randomCustomerName());
        ps.setString(5, randomIrishMobile());
        ps.setString(6, pick(MOBILE_OPERATORS));
        ps.setString(7, content);
        ps.setBoolean(8, enroute);
        ps.setString(9, reportStatus);
        if (reportId != null) {
            ps.setObject(10, reportId);
        } else {
            ps.setNull(10, Types.OTHER);
        }
        ps.setString(11, reportContent);
    }

    private static String randomCustomerName() {
        return ThreadLocalRandom.current().nextInt(3) == 0
                ? pick(COMPANIES)
                : pick(FIRST_NAMES) + " " + pick(LAST_NAMES);
    }

    private static String randomIrishMobile() {
        return "+353" + pick(MOBILE_PREFIXES)
                + String.format("%07d", ThreadLocalRandom.current().nextInt(10_000_000));
    }

    private static String fill(String template) {
        return template.contains("%d")
                ? String.format(template, ThreadLocalRandom.current().nextInt(1, 100_000))
                : template;
    }

    private static <T> T pick(T[] values) {
        return values[ThreadLocalRandom.current().nextInt(values.length)];
    }
}
