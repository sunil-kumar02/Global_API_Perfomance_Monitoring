package org.example;

import org.example.analysis.Comparison;
import org.example.analysis.ComparisonRow;
import org.example.config.Config;
import org.example.runner.LoadRunner;
import org.example.store.ResultStore;
import org.example.web.Dashboard;

import java.util.Comparator;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * One run = every user in users.csv calls every API in apis.txt. P90/P95/P99 are computed per API
 * for the run and compared with the average of the previous runs.
 *
 * Usage:
 *   once                     do one run, store it, print the comparison
 *   schedule [intervalSec]   do a run every intervalSec (default 3600) and print the comparison
 *   report                   print the comparison for the latest stored run (no new calls)
 *   dashboard [port]         web UI at http://localhost:8080
 *
 * Settings (-D...): see {@link Config}.
 */
public class Main {

    public static void main(String[] args) throws Exception {
        String mode = args.length > 0 ? args[0] : "once";
        switch (mode) {
            case "once" -> {
                try (ResultStore store = new ResultStore(Config.DB_PATH)) {
                    LoadRunner.run(store);
                    printReport(store);
                }
            }
            case "schedule" -> schedule(args.length > 1 ? Long.parseLong(args[1]) : 3600);
            case "dashboard" -> {
                int port = args.length > 1 ? Integer.parseInt(args[1]) : 8080;
                ResultStore store = new ResultStore(Config.DB_PATH);
                new Dashboard(store).start(port);
                System.out.println("Dashboard: http://localhost:" + port + "  (Ctrl+C to stop)");
            }
            case "report" -> {
                try (ResultStore store = new ResultStore(Config.DB_PATH)) {
                    printReport(store);
                }
            }
            default -> System.err.println("Unknown mode '" + mode + "'. Use: once | schedule [sec] | dashboard [port] | report");
        }
    }

    static void schedule(long intervalSec) throws InterruptedException {
        ResultStore store = new ResultStore(Config.DB_PATH);
        ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor();
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            scheduler.shutdownNow();
            store.close();
        }));
        // Fixed delay: the next run starts only after the previous one finished, so runs never overlap.
        scheduler.scheduleWithFixedDelay(() -> {
            try {
                LoadRunner.run(store);
                printReport(store);
            } catch (Exception e) {
                // keep the schedule alive if one run fails
                System.err.println("Run failed: " + e);
            }
        }, 0, intervalSec, TimeUnit.SECONDS);
        System.out.println("Scheduled every " + intervalSec + "s. Ctrl+C to stop.");
        scheduler.awaitTermination(Long.MAX_VALUE, TimeUnit.DAYS);
    }

    static void printReport(ResultStore store) {
        var statsByRun = store.statsByRun();
        if (statsByRun.isEmpty()) {
            System.out.println("No runs stored yet. Use mode 'once' first.");
            return;
        }
        List<ComparisonRow> rows = Comparison.compare(statsByRun, Config.BASELINE_RUNS,
                Config.ALERT_PCT, Config.ALERT_MIN_MS);
        rows.sort(Comparator.comparingLong((ComparisonRow r) -> r.current().p95()).reversed());

        String latest = statsByRun.keySet().stream().reduce((a, b) -> b).orElse("");
        System.out.printf("%nLatest run: %s | runs stored: %d | baseline: average of up to %d earlier runs | "
                        + "ALERT if slower than baseline by > %.0f%% and > %d ms%n%n",
                latest, statsByRun.size(), Config.BASELINE_RUNS, Config.ALERT_PCT, Config.ALERT_MIN_MS);
        System.out.printf("%-24s %6s %5s %7s %6s %6s %6s | %8s %8s %8s | %s%n",
                "API", "calls", "fail", "avg", "P90", "P95", "P99", "dP90", "dP95", "dP99", "status");
        for (ComparisonRow r : rows) {
            var s = r.current();
            System.out.printf("%-24s %6d %5d %7.1f %6d %6d %6d | %8s %8s %8s | %s%n",
                    s.apiName(), s.samples(), s.failures(), s.avg(), s.p90(), s.p95(), s.p99(),
                    delta(r.deltaP90()), delta(r.deltaP95()), delta(r.deltaP99()), r.status());
        }
        long alerts = rows.stream().filter(r -> ComparisonRow.ALERT.equals(r.status())).count();
        System.out.println();
        System.out.println(alerts == 0 ? "All APIs OK: no major change against the baseline."
                : alerts + " API(s) slower than baseline: status ALERT.");
        System.out.println();
    }

    private static String delta(Double pct) {
        return pct == null ? "-" : String.format("%+.1f%%", pct);
    }
}
