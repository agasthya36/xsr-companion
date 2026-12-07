package com.xsr.companion.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;

public class ChartAndPreviewMathTest {

    @Test
    public void gapDetectionUsesMedianAndFloor() {
        assertFalse(RideChartView.isGap(9_000L, 3_000L));   // 3x median, under floor... =9000 not >15000
        assertFalse(RideChartView.isGap(15_000L, 3_000L));  // boundary, not greater
        assertTrue(RideChartView.isGap(15_001L, 3_000L));
        assertTrue(RideChartView.isGap(40_000L, 3_000L));
        assertFalse(RideChartView.isGap(20_000L, 10_000L)); // 20s < 3x10s
        assertTrue(RideChartView.isGap(31_000L, 10_000L));
    }

    @Test
    public void medianIntervalPicksMiddleValue() {
        long[] ts = {0, 3_000, 6_500, 9_500, 30_000};
        // intervals: 3000, 3500, 3000, 20500 -> sorted middle (idx2) = 3500
        assertEquals(3_500L, RideChartView.medianIntervalMs(ts));
        assertEquals(0L, RideChartView.medianIntervalMs(new long[]{5}));
    }

    @Test
    public void axisMaxRoundsUpWithFloor() {
        assertEquals(20, RideChartView.axisMaxFor(0, 10, 20));
        assertEquals(20, RideChartView.axisMaxFor(13, 10, 20));
        assertEquals(90, RideChartView.axisMaxFor(88, 10, 20));
        assertEquals(9000, RideChartView.axisMaxFor(8_200, 1000, 3000));
    }

    @Test
    public void durationFormattingMatchesSummaryStyle() {
        assertEquals("30m 51s", RideChartView.formatDurationMs(1_851_000L));
        assertEquals("1h 05m", RideChartView.formatDurationMs(3_900_000L));
    }

    @Test
    public void normalizeCentersDegenerateAndFlipsY() {
        List<double[]> single = Arrays.asList(new double[]{14.85, 75.60});
        float[][] one = RoutePreviewView.normalize(single);
        assertEquals(0.5f, one[0][0], 1e-6);
        assertEquals(0.5f, one[0][1], 1e-6);

        List<double[]> pair = Arrays.asList(
                new double[]{14.0, 75.0},
                new double[]{15.0, 76.0});
        float[][] two = RoutePreviewView.normalize(pair);
        // first point: west + south -> x=0, y=1 (flipped); second: x=1, y=0
        assertEquals(0f, two[0][0], 1e-6);
        assertEquals(1f, two[0][1], 1e-6);
        assertEquals(1f, two[1][0], 1e-6);
        assertEquals(0f, two[1][1], 1e-6);
    }
}
