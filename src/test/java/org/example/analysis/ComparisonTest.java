package org.example.analysis;

import org.example.model.LatencyStats;
import org.testng.Assert;
import org.testng.annotations.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class ComparisonTest {

    private static LatencyStats stats(long p90, long p95, long p99) {
        return new LatencyStats("api", 100, 0, p95, p90, p95, p99, p99);
    }

    private static Map<String, List<LatencyStats>> runs(LatencyStats... perRun) {
        Map<String, List<LatencyStats>> m = new LinkedHashMap<>();
        for (int i = 0; i < perRun.length; i++) {
            m.put("run" + i, List.of(perRun[i]));
        }
        return m;
    }

    @Test
    public void firstRunHasNoBaseline() {
        List<ComparisonRow> rows = Comparison.compare(runs(stats(100, 120, 150)), 5, 20, 50);
        Assert.assertEquals(rows.get(0).status(), ComparisonRow.NO_BASELINE);
    }

    @Test
    public void stableLatencyIsOk() {
        var rows = Comparison.compare(runs(stats(100, 120, 150), stats(100, 120, 150), stats(105, 125, 155)), 5, 20, 50);
        Assert.assertEquals(rows.get(0).status(), ComparisonRow.OK);
    }

    @Test
    public void bigIncreaseIsAlert() {
        var rows = Comparison.compare(runs(stats(100, 120, 150), stats(100, 120, 150), stats(100, 300, 150)), 5, 20, 50);
        ComparisonRow r = rows.get(0);
        Assert.assertEquals(r.status(), ComparisonRow.ALERT);
        Assert.assertEquals(r.baseP95(), 120.0, 0.0001);
        Assert.assertEquals(r.deltaP95(), 150.0, 0.0001);
    }

    @Test
    public void smallAbsoluteIncreaseIsIgnoredEvenIfLargePercent() {
        // 10 ms -> 30 ms is +200% but only +20 ms, below the 50 ms noise floor.
        var rows = Comparison.compare(runs(stats(10, 10, 10), stats(30, 30, 30)), 5, 20, 50);
        Assert.assertEquals(rows.get(0).status(), ComparisonRow.OK);
    }

    @Test
    public void baselineUsesOnlyTheLastNRuns() {
        // Baseline window of 1 run: compares with the run just before, not the slow first run.
        var rows = Comparison.compare(runs(stats(900, 900, 900), stats(100, 100, 100), stats(105, 105, 105)), 1, 20, 50);
        Assert.assertEquals(rows.get(0).baseP95(), 100.0, 0.0001);
        Assert.assertEquals(rows.get(0).status(), ComparisonRow.OK);
    }

    @Test
    public void noRunsGivesNoRows() {
        Assert.assertTrue(Comparison.compare(new LinkedHashMap<>(), 5, 20, 50).isEmpty());
    }
}
