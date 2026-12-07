package com.xsr.companion.util;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.List;

public class DebugSeedTrackTest {

    @Test
    public void trackIsDeterministicForSameSeed() {
        List<DebugSeedData.TrackPoint> a =
                DebugSeedData.generateTrack(7, 1_000_000L, 120, 14.85, 75.60, true);
        List<DebugSeedData.TrackPoint> b =
                DebugSeedData.generateTrack(7, 1_000_000L, 120, 14.85, 75.60, true);
        assertEquals(a.size(), b.size());
        for (int i = 0; i < a.size(); i++) {
            assertEquals(a.get(i).latitude, b.get(i).latitude, 0.0);
            assertEquals(a.get(i).speedKmh, b.get(i).speedKmh);
        }
    }

    @Test
    public void trackStaysNearHubWithSaneTelemetry() {
        List<DebugSeedData.TrackPoint> track =
                DebugSeedData.generateTrack(99, 2_000_000L, 200, 14.85, 75.60, true);
        assertEquals(200, track.size());
        long prev = 0;
        boolean sawStop = false;
        boolean sawCruise = false;
        for (DebugSeedData.TrackPoint p : track) {
            assertTrue(Math.abs(p.latitude - 14.85) < 0.05);
            assertTrue(Math.abs(p.longitude - 75.60) < 0.05);
            assertTrue(p.speedKmh >= 0 && p.speedKmh <= 110);
            assertTrue(p.rpm >= 1000 && p.rpm <= 9500);
            assertTrue(p.coolantTemp >= 60 && p.coolantTemp <= 105);
            assertTrue(p.throttlePct >= 0 && p.throttlePct <= 100);
            if (prev != 0) assertEquals(3_000L, p.timestamp - prev);
            prev = p.timestamp;
            if (p.speedKmh == 0) sawStop = true;
            if (p.speedKmh > 30) sawCruise = true;
        }
        assertTrue(sawStop);
        assertTrue(sawCruise);
    }

    @Test
    public void gpsFlagIsRespected() {
        List<DebugSeedData.TrackPoint> track =
                DebugSeedData.generateTrack(5, 3_000_000L, 20, 14.85, 75.60, false);
        for (DebugSeedData.TrackPoint p : track) {
            assertTrue(!p.hasGps);
        }
    }
}
