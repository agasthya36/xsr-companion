package com.xsr.companion.data;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class RideMergeTest {

    private static RideDatabaseHelper.RideSummary ride(long id, long start, long end,
                                                       int duration, int moving, double dist,
                                                       int top, int avgRpm, int movingForRpm,
                                                       double fuel, String notes) {
        RideDatabaseHelper.RideSummary r = new RideDatabaseHelper.RideSummary();
        r.id = id;
        r.startTime = start;
        r.endTime = end;
        r.durationSec = duration;
        r.movingSec = moving;
        r.distanceKm = dist;
        r.topSpeedKmh = top;
        r.avgRpm = avgRpm;
        r.fuelUsedL = fuel;
        r.startOdoKm = 100.0;
        r.endOdoKm = 100.0 + dist;
        r.notes = notes;
        return r;
    }

    @Test
    public void mergeAddsUpDurationsDistancesAndFuel() {
        List<RideDatabaseHelper.RideSummary> in = Arrays.asList(
                ride(1, 1000, 2000, 60, 50, 1.0, 40, 3000, 50, 0.05, null),
                ride(2, 3000, 4000, 60, 30, 0.5, 60, 5000, 30, 0.02, null));
        RideDatabaseHelper.MergedRide m = RideDatabaseHelper.MergedRide.compute(in);
        assertEquals(1000, m.startTime);
        assertEquals(4000, m.endTime);
        assertEquals(120, m.durationSec);
        assertEquals(80, m.movingSec);
        assertEquals(1.5, m.distanceKm, 1e-9);
        assertEquals(0.07, m.fuelUsedL, 1e-9);
        assertEquals(60, m.topSpeedKmh);
        // Gap between the fragments (2000 -> 3000) is excluded from durations.
        assertEquals(120, m.durationSec);
    }

    @Test
    public void mergeSortsUnsortedInputAndWeightsAvgRpm() {
        List<RideDatabaseHelper.RideSummary> in = Arrays.asList(
                ride(2, 3000, 4000, 60, 30, 0.5, 60, 5000, 30, 0.02, "second"),
                ride(1, 1000, 2000, 60, 50, 1.0, 40, 3000, 50, 0.05, "first"));
        RideDatabaseHelper.MergedRide m = RideDatabaseHelper.MergedRide.compute(in);
        assertEquals(1000, m.startTime);
        assertEquals(100.0, m.startOdoKm, 1e-9);
        // Weighted by moving seconds: (3000*50 + 5000*30) / 80 = 3750.
        assertEquals(3750, m.avgRpm);
        assertEquals("first / second", m.notes);
    }

    @Test
    public void mergeDerivesAvgSpeedFromMovingTime() {
        List<RideDatabaseHelper.RideSummary> in = new ArrayList<>();
        in.add(ride(1, 1000, 4600, 3600, 1800, 30.0, 90, 4000, 1800, 1.0, null));
        RideDatabaseHelper.MergedRide m = RideDatabaseHelper.MergedRide.compute(in);
        assertEquals(60.0, m.avgSpeedKmh, 1e-9);
        assertEquals(30.0, m.avgMileageKmL, 1e-9);
    }

    @Test
    public void mergeDedupesNotesAndHandlesNulls() {
        List<RideDatabaseHelper.RideSummary> in = Arrays.asList(
                ride(1, 1000, 2000, 60, 50, 1.0, 40, 3000, 50, 0.05, "commute"),
                ride(2, 3000, 4000, 60, 30, 0.5, 60, 5000, 30, 0.02, "commute"));
        RideDatabaseHelper.MergedRide m = RideDatabaseHelper.MergedRide.compute(in);
        assertEquals("commute", m.notes);

        List<RideDatabaseHelper.RideSummary> bare = Arrays.asList(
                ride(1, 1000, 2000, 60, 50, 1.0, 40, 3000, 50, 0.05, null),
                ride(2, 3000, 4000, 60, 30, 0.5, 60, 5000, 30, 0.02, "  "));
        assertNull(RideDatabaseHelper.MergedRide.compute(bare).notes);
    }
}
