package org.example.model;

import org.testng.Assert;
import org.testng.annotations.Test;

import java.util.List;
import java.util.stream.LongStream;

public class LatencyStatsTest {

    @Test
    public void percentilesUseNearestRank() {
        List<Long> times = LongStream.rangeClosed(1, 100).boxed().toList();
        LatencyStats s = LatencyStats.compute("api", times, 2);
        Assert.assertEquals(s.p90(), 90);
        Assert.assertEquals(s.p95(), 95);
        Assert.assertEquals(s.p99(), 99);
        Assert.assertEquals(s.max(), 100);
        Assert.assertEquals(s.avg(), 50.5, 0.0001);
        Assert.assertEquals(s.failures(), 2);
    }

    @Test
    public void singleSampleIsEveryPercentile() {
        LatencyStats s = LatencyStats.compute("api", List.of(250L), 0);
        Assert.assertEquals(s.p90(), 250);
        Assert.assertEquals(s.p99(), 250);
    }

    @Test
    public void emptyInputGivesZeros() {
        LatencyStats s = LatencyStats.compute("api", List.of(), 5);
        Assert.assertEquals(s.samples(), 0);
        Assert.assertEquals(s.p95(), 0);
        Assert.assertEquals(s.failures(), 5);
    }

    @Test
    public void unsortedInputIsSortedFirst() {
        LatencyStats s = LatencyStats.compute("api", List.of(300L, 100L, 200L), 0);
        Assert.assertEquals(s.p90(), 300);
        Assert.assertEquals(s.max(), 300);
    }
}
