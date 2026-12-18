package org.example.model;

import java.util.Arrays;
import java.util.List;

/** Latency summary for one API. Percentiles use the nearest-rank method. */
public record LatencyStats(String apiName, int samples, int failures, double avg,
                           long p90, long p95, long p99, long max) {

    public static LatencyStats compute(String apiName, List<Long> timesMs, int failures) {
        if (timesMs.isEmpty()) {
            return new LatencyStats(apiName, 0, failures, 0, 0, 0, 0, 0);
        }
        long[] sorted = timesMs.stream().mapToLong(Long::longValue).sorted().toArray();
        double avg = Arrays.stream(sorted).average().orElse(0);
        return new LatencyStats(apiName, sorted.length, failures, avg,
                percentile(sorted, 90), percentile(sorted, 95), percentile(sorted, 99),
                sorted[sorted.length - 1]);
    }

    static long percentile(long[] sorted, double p) {
        int rank = (int) Math.ceil(p / 100.0 * sorted.length);
        return sorted[Math.max(0, Math.min(sorted.length, rank) - 1)];
    }
}
