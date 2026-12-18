package org.example.analysis;

import org.example.model.LatencyStats;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Compares the latest run's percentiles with the average of the runs before it. */
public final class Comparison {

    private Comparison() {
    }

    /**
     * @param statsByRun   stats per run, oldest first (as returned by ResultStore.statsByRun)
     * @param baselineRuns how many runs before the latest to average
     * @param alertPct   percentile increase (percent) above which an API gets ALERT...
     * @param alertMinMs ...provided it also increased by more than this many milliseconds
     */
    public static List<ComparisonRow> compare(Map<String, List<LatencyStats>> statsByRun,
                                              int baselineRuns, double alertPct, long alertMinMs) {
        List<ComparisonRow> rows = new ArrayList<>();
        if (statsByRun.isEmpty()) {
            return rows;
        }
        List<String> runIds = new ArrayList<>(statsByRun.keySet());
        int latestIdx = runIds.size() - 1;
        int from = Math.max(0, latestIdx - baselineRuns);
        List<List<LatencyStats>> previous = new ArrayList<>();
        for (int i = from; i < latestIdx; i++) {
            previous.add(statsByRun.get(runIds.get(i)));
        }

        for (LatencyStats cur : statsByRun.get(runIds.get(latestIdx))) {
            List<LatencyStats> history = new ArrayList<>();
            for (List<LatencyStats> run : previous) {
                run.stream().filter(s -> s.apiName().equals(cur.apiName()) && s.samples() > 0)
                        .findFirst().ifPresent(history::add);
            }
            if (cur.samples() == 0) {
                rows.add(new ComparisonRow(cur.apiName(), cur, null, null, null, null, null, null,
                        ComparisonRow.NO_DATA));
                continue;
            }
            if (history.isEmpty()) {
                rows.add(new ComparisonRow(cur.apiName(), cur, null, null, null, null, null, null,
                        ComparisonRow.NO_BASELINE));
                continue;
            }
            double b90 = history.stream().mapToLong(LatencyStats::p90).average().orElse(0);
            double b95 = history.stream().mapToLong(LatencyStats::p95).average().orElse(0);
            double b99 = history.stream().mapToLong(LatencyStats::p99).average().orElse(0);
            boolean alert = isMajorIncrease(cur.p90(), b90, alertPct, alertMinMs)
                    || isMajorIncrease(cur.p95(), b95, alertPct, alertMinMs)
                    || isMajorIncrease(cur.p99(), b99, alertPct, alertMinMs);
            rows.add(new ComparisonRow(cur.apiName(), cur, b90, b95, b99,
                    pct(cur.p90(), b90), pct(cur.p95(), b95), pct(cur.p99(), b99),
                    alert ? ComparisonRow.ALERT : ComparisonRow.OK));
        }
        return rows;
    }

    static boolean isMajorIncrease(long current, double baseline, double alertPct, long alertMinMs) {
        double increase = current - baseline;
        return increase > alertMinMs && baseline > 0 && increase / baseline * 100 > alertPct;
    }

    private static Double pct(long current, double baseline) {
        return baseline > 0 ? (current - baseline) / baseline * 100 : null;
    }
}
