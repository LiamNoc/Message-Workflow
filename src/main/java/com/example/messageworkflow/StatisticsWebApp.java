package com.example.messageworkflow;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.awt.Desktop;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.BindException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Shows message_workflow statistics in the browser.
 *
 * Starts a small web server on this computer only (localhost), opens the
 * default browser on it, and keeps running until you press Ctrl+C.
 *
 * Pages:
 *   /                     overview
 *   /operators            grouped by mobile operator
 *   /customers            grouped by customer (source)
 *   /customers-operators  grouped by customer and mobile operator
 * Data:
 *   /api/stats                    overview numbers as JSON
 *   /api/groups?by=operator       grouped numbers as JSON
 *                 (by = operator | customer | customer-operator)
 *   Both accept &period=last-hour | last-4-hours | last-8-hours | today |
 *                       yesterday | this-week | all (default all)
 *
 * Port: PORT environment variable, default 8080 (falls back to a free port if taken).
 * Set OPEN_BROWSER=false to skip opening the browser.
 */
public class StatisticsWebApp {

    /** Page path -> bundled resource and content type. */
    private static final Map<String, String[]> STATIC_FILES = Map.of(
            "/", new String[]{"/web/overview.html", "text/html"},
            "/operators", new String[]{"/web/grouped.html", "text/html"},
            "/customers", new String[]{"/web/grouped.html", "text/html"},
            "/customers-operators", new String[]{"/web/grouped.html", "text/html"},
            "/style.css", new String[]{"/web/style.css", "text/css"},
            "/common.js", new String[]{"/web/common.js", "text/javascript"}
    );

    public static void main(String[] args) throws IOException {
        HttpServer server = startServer(preferredPort());
        server.createContext("/", StatisticsWebApp::handleStatic);
        server.createContext("/api/stats", StatisticsWebApp::handleStats);
        server.createContext("/api/groups", StatisticsWebApp::handleGroups);
        server.start();

        URI uri = URI.create("http://localhost:" + server.getAddress().getPort() + "/");
        System.out.println("Statistics page: " + uri);
        System.out.println("Press Ctrl+C to stop.");
        openBrowser(uri);
    }

    private static int preferredPort() {
        String port = System.getenv("PORT");
        return port == null || port.isBlank() ? 8080 : Integer.parseInt(port.trim());
    }

    private static HttpServer startServer(int port) throws IOException {
        InetAddress loopback = InetAddress.getLoopbackAddress();
        try {
            return HttpServer.create(new InetSocketAddress(loopback, port), 0);
        } catch (BindException e) {
            System.out.println("Port " + port + " is in use, picking a free one.");
            return HttpServer.create(new InetSocketAddress(loopback, 0), 0);
        }
    }

    private static void openBrowser(URI uri) {
        if ("false".equalsIgnoreCase(System.getenv("OPEN_BROWSER"))) {
            return;
        }
        try {
            if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
                Desktop.getDesktop().browse(uri);
                return;
            }
        } catch (IOException | UnsupportedOperationException e) {
            // fall through to the message below
        }
        System.out.println("Could not open a browser automatically; open the address above yourself.");
    }

    // ---- handlers ---------------------------------------------------------

    private static void handleStatic(HttpExchange ex) throws IOException {
        String[] file = STATIC_FILES.get(ex.getRequestURI().getPath());
        if (file == null) {
            send(ex, 404, "text/plain", "Not found");
            return;
        }
        try (InputStream in = StatisticsWebApp.class.getResourceAsStream(file[0])) {
            if (in == null) {
                send(ex, 500, "text/plain", file[0] + " is missing from the build");
                return;
            }
            send(ex, 200, file[1], new String(in.readAllBytes(), StandardCharsets.UTF_8));
        }
    }

    private static void handleStats(HttpExchange ex) throws IOException {
        Period period = Period.fromId(queryParam(ex, "period"));
        Period.Range range = period.range(ZonedDateTime.now());
        try {
            send(ex, 200, "application/json", statsJson(Stats.load(range), period, range));
        } catch (Exception e) {
            sendError(ex, 500, e);
        }
    }

    private static void handleGroups(HttpExchange ex) throws IOException {
        String by = queryParam(ex, "by");
        GroupStats.Grouping grouping = GroupStats.Grouping.fromId(by == null ? "" : by);
        if (grouping == null) {
            send(ex, 400, "application/json",
                    "{\"error\":\"by must be operator, customer or customer-operator\"}");
            return;
        }
        Period period = Period.fromId(queryParam(ex, "period"));
        Period.Range range = period.range(ZonedDateTime.now());
        try {
            send(ex, 200, "application/json",
                    groupsJson(grouping, GroupStats.load(grouping, range), period, range));
        } catch (Exception e) {
            sendError(ex, 500, e);
        }
    }

    // ---- JSON -------------------------------------------------------------

    /** The selected period and the list of all periods, for the page's dropdown. */
    private static String periodJson(Period p, Period.Range r) {
        return "\"period\":{\"id\":" + jsonString(p.id) + ",\"label\":" + jsonString(p.label)
                + ",\"from\":" + jsonTime(r.from()) + ",\"to\":" + jsonTime(r.to()) + "},"
                + "\"periods\":[" + java.util.Arrays.stream(Period.values())
                        .map(x -> "{\"id\":" + jsonString(x.id) + ",\"label\":" + jsonString(x.label) + "}")
                        .collect(Collectors.joining(",")) + "],";
    }

    private static String statsJson(Stats s, Period p, Period.Range r) {
        return "{"
                + periodJson(p, r)
                + "\"firstAt\":" + jsonTime(s.firstAt()) + ","
                + "\"lastAt\":" + jsonTime(s.lastAt()) + ","
                + "\"loadedAt\":" + jsonTime(OffsetDateTime.now()) + ","
                + "\"metrics\":[" + Stats.METRICS.stream()
                        .map(m -> "{\"key\":" + jsonString(m.key()) + ",\"label\":" + jsonString(m.label()) + "}")
                        .collect(Collectors.joining(",")) + "],"
                + "\"ao\":" + countsJson(s.ao()) + ","
                + "\"mo\":" + countsJson(s.mo()) + ","
                + "\"all\":" + countsJson(s.all())
                + "}";
    }

    private static String countsJson(Stats.Counts c) {
        return String.format(Locale.ROOT,
                "{\"total\":%d,\"enroute\":%d,\"pending\":%d,\"successful\":%d,\"failed\":%d}",
                c.total(), c.enroute(), c.pending(), c.successful(), c.failed());
    }

    private static String groupsJson(GroupStats.Grouping g, List<GroupStats.Row> rows, Period p, Period.Range range) {
        return "{"
                + periodJson(p, range)
                + "\"by\":" + jsonString(g.id) + ","
                + "\"keyLabels\":" + jsonArray(g.labels) + ","
                + "\"loadedAt\":" + jsonTime(OffsetDateTime.now()) + ","
                + "\"rows\":[" + rows.stream().map(r -> String.format(Locale.ROOT,
                        "{\"keys\":%s,\"total\":%d,\"ao\":%d,\"mo\":%d,\"enroute\":%d,"
                                + "\"pending\":%d,\"successful\":%d,\"failed\":%d}",
                        jsonArray(r.keys()), r.total(), r.ao(), r.mo(), r.enroute(),
                        r.pending(), r.successful(), r.failed()))
                        .collect(Collectors.joining(",")) + "]"
                + "}";
    }

    private static String jsonArray(List<String> values) {
        return values.stream().map(StatisticsWebApp::jsonString).collect(Collectors.joining(",", "[", "]"));
    }

    private static String jsonTime(OffsetDateTime t) {
        return t == null ? "null" : jsonString(DateTimeFormatter.ISO_OFFSET_DATE_TIME.format(t));
    }

    private static String jsonString(String s) {
        StringBuilder sb = new StringBuilder("\"");
        for (char c : s.toCharArray()) {
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                default -> {
                    if (c < 0x20) {
                        sb.append(String.format("\\u%04x", (int) c));
                    } else {
                        sb.append(c);
                    }
                }
            }
        }
        return sb.append('"').toString();
    }

    // ---- HTTP helpers -----------------------------------------------------

    private static String queryParam(HttpExchange ex, String name) {
        String query = ex.getRequestURI().getQuery();
        if (query == null) {
            return null;
        }
        for (String pair : query.split("&")) {
            int eq = pair.indexOf('=');
            if (eq > 0 && pair.substring(0, eq).equals(name)) {
                return pair.substring(eq + 1);
            }
        }
        return null;
    }

    private static void sendError(HttpExchange ex, int status, Exception e) throws IOException {
        send(ex, status, "application/json", "{\"error\":" + jsonString(String.valueOf(e.getMessage())) + "}");
    }

    private static void send(HttpExchange ex, int status, String contentType, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", contentType + "; charset=utf-8");
        ex.getResponseHeaders().set("Cache-Control", "no-store");
        ex.sendResponseHeaders(status, bytes.length);
        try (OutputStream out = ex.getResponseBody()) {
            out.write(bytes);
        }
    }
}
