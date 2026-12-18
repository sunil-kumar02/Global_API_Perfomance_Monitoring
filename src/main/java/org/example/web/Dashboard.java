package org.example.web;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.example.analysis.Comparison;
import org.example.analysis.ComparisonRow;
import org.example.config.Config;
import org.example.model.LatencyStats;
import org.example.runner.LoadRunner;
import org.example.store.ResultStore;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Collectors;

/** Small local web UI (bound to 127.0.0.1) to start runs and compare them with earlier runs. */
public class Dashboard {

    /** Number of most recent runs shown on the trend chart. */
    private static final int TREND_RUNS = 30;

    private final ResultStore store;
    private final AtomicBoolean running = new AtomicBoolean(false);

    public Dashboard(ResultStore store) {
        this.store = store;
    }

    public HttpServer start(int port) throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", port), 0);
        // A run takes minutes; extra threads keep the page responsive meanwhile.
        server.setExecutor(Executors.newFixedThreadPool(4));
        server.createContext("/", this::page);
        server.createContext("/api/compare", ex -> json(ex, 200, compareJson()));
        server.createContext("/api/trend", ex -> json(ex, 200, trendJson()));
        server.createContext("/api/run", this::run);
        server.start();
        return server;
    }

    private void page(HttpExchange ex) throws IOException {
        if (!ex.getRequestURI().getPath().equals("/")) {
            json(ex, 404, "{\"error\":\"not found\"}");
            return;
        }
        try (InputStream in = Dashboard.class.getResourceAsStream("/static/index.html")) {
            send(ex, 200, "text/html; charset=utf-8", in.readAllBytes());
        }
    }

    private void run(HttpExchange ex) throws IOException {
        if (!ex.getRequestMethod().equals("POST")) {
            json(ex, 405, "{\"error\":\"use POST\"}");
            return;
        }
        if (!running.compareAndSet(false, true)) {
            json(ex, 409, "{\"error\":\"a run is already in progress\"}");
            return;
        }
        try {
            LoadRunner.run(store);
        } catch (RuntimeException e) {
            json(ex, 500, "{\"error\":" + q(String.valueOf(e.getMessage())) + "}");
            return;
        } finally {
            running.set(false);
        }
        json(ex, 200, compareJson());
    }

    private String compareJson() {
        Map<String, List<LatencyStats>> byRun = store.statsByRun();
        List<ComparisonRow> rows = Comparison.compare(byRun, Config.BASELINE_RUNS,
                Config.ALERT_PCT, Config.ALERT_MIN_MS);
        String latest = byRun.keySet().stream().reduce((a, b) -> b).orElse(null);
        String body = rows.stream().map(r -> {
            LatencyStats s = r.current();
            return "{\"api\":" + q(s.apiName()) + ",\"samples\":" + s.samples() + ",\"failures\":" + s.failures()
                    + ",\"avg\":" + num(s.avg()) + ",\"p90\":" + s.p90() + ",\"p95\":" + s.p95()
                    + ",\"p99\":" + s.p99() + ",\"max\":" + s.max()
                    + ",\"b90\":" + num(r.baseP90()) + ",\"b95\":" + num(r.baseP95()) + ",\"b99\":" + num(r.baseP99())
                    + ",\"d90\":" + num(r.deltaP90()) + ",\"d95\":" + num(r.deltaP95()) + ",\"d99\":" + num(r.deltaP99())
                    + ",\"status\":" + q(r.status()) + "}";
        }).collect(Collectors.joining(","));
        return "{\"slowMs\":" + Config.SLOW_MS + ",\"alertPct\":" + num(Config.ALERT_PCT)
                + ",\"baselineRuns\":" + Config.BASELINE_RUNS + ",\"runCount\":" + byRun.size()
                + ",\"runId\":" + (latest == null ? "null" : q(latest)) + ",\"rows\":[" + body + "]}";
    }

    /** P90/P95/P99 of each API for the last runs, so the chart shows how they move run over run. */
    private String trendJson() {
        Map<String, List<LatencyStats>> byRun = store.statsByRun();
        List<String> runs = new ArrayList<>(byRun.keySet());
        runs = runs.subList(Math.max(0, runs.size() - TREND_RUNS), runs.size());
        List<String> apis = byRun.values().stream().flatMap(List::stream).map(LatencyStats::apiName)
                .distinct().sorted().toList();
        StringBuilder sb = new StringBuilder("{\"runs\":[");
        sb.append(runs.stream().map(Dashboard::q).collect(Collectors.joining(",")));
        sb.append("],\"series\":{");
        List<String> apiJson = new ArrayList<>();
        for (String api : apis) {
            StringBuilder p90 = new StringBuilder();
            StringBuilder p95 = new StringBuilder();
            StringBuilder p99 = new StringBuilder();
            for (int i = 0; i < runs.size(); i++) {
                LatencyStats s = byRun.get(runs.get(i)).stream()
                        .filter(x -> x.apiName().equals(api) && x.samples() > 0).findFirst().orElse(null);
                String sep = i == 0 ? "" : ",";
                p90.append(sep).append(s == null ? "null" : s.p90());
                p95.append(sep).append(s == null ? "null" : s.p95());
                p99.append(sep).append(s == null ? "null" : s.p99());
            }
            apiJson.add(q(api) + ":{\"p90\":[" + p90 + "],\"p95\":[" + p95 + "],\"p99\":[" + p99 + "]}");
        }
        return sb.append(String.join(",", apiJson)).append("}}").toString();
    }

    private static String num(Double d) {
        return d == null ? "null" : String.format(Locale.ROOT, "%.1f", d);
    }

    private static String q(String s) {
        StringBuilder sb = new StringBuilder("\"");
        for (char c : s.toCharArray()) {
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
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

    private static void json(HttpExchange ex, int code, String body) throws IOException {
        send(ex, code, "application/json; charset=utf-8", body.getBytes(StandardCharsets.UTF_8));
    }

    private static void send(HttpExchange ex, int code, String type, byte[] body) throws IOException {
        ex.getResponseHeaders().set("Content-Type", type);
        ex.sendResponseHeaders(code, body.length);
        try (OutputStream out = ex.getResponseBody()) {
            out.write(body);
        }
    }
}
