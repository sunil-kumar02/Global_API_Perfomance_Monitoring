package org.example.analysis;

import org.example.model.LatencyStats;

/**
 * Latest run versus the baseline for one API. Baseline and delta fields are null when there is no
 * earlier run to compare with. Deltas are percent change: (current - baseline) / baseline * 100.
 */
public record ComparisonRow(String api, LatencyStats current,
                            Double baseP90, Double baseP95, Double baseP99,
                            Double deltaP90, Double deltaP95, Double deltaP99,
                            String status) {

    public static final String OK = "OK";
    public static final String ALERT = "ALERT";
    public static final String NO_BASELINE = "NO BASELINE";
    public static final String NO_DATA = "NO DATA";
}
