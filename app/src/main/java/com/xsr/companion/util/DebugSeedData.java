package com.xsr.companion.util;

import android.content.Context;

import com.xsr.companion.data.RideDatabaseHelper;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Debug-only demo data. The track generator is pure Java so it is covered by
 * unit tests; the database writer is thin glue over the tested insert and
 * finalize paths. Only ever called from debug builds.
 */
public final class DebugSeedData {

    private DebugSeedData() {}

    public static final class TrackPoint {
        public long timestamp;
        public double latitude;
        public double longitude;
        public boolean hasGps;
        public float accuracyM;
        public int speedKmh;
        public int rpm;
        public double throttlePct;
        public int coolantTemp;
    }

    /**
     * Generates a loop-like ride track: cruise segments with sine variation
     * plus occasional stops. Timestamps are 3 s apart starting at
     * {@code startMs}.
     */
    public static List<TrackPoint> generateTrack(long seed, long startMs, int count,
                                                 double centerLat, double centerLon,
                                                 boolean withGps) {
        List<TrackPoint> out = new ArrayList<>(count);
        Random rnd = new Random(seed);
        double radiusKm = 0.6 + rnd.nextDouble() * 1.8;
        double angle = rnd.nextDouble() * Math.PI * 2.0;
        double angleStep = (Math.PI * 2.0) / Math.max(1, count);
        for (int i = 0; i < count; i++) {
            TrackPoint p = new TrackPoint();
            p.timestamp = startMs + i * 3_000L;
            double wobble = 1.0 + 0.25 * Math.sin(i * 0.35 + seed);
            double r = radiusKm * wobble;
            double a = angle + i * angleStep;
            // ~111.32 km per degree latitude; longitude scaled by cos(lat).
            p.latitude = centerLat + (r * Math.cos(a)) / 111.32;
            p.longitude = centerLon + (r * Math.sin(a)) / (111.32 * Math.cos(Math.toRadians(centerLat)));
            p.hasGps = withGps;
            p.accuracyM = withGps ? 5f + rnd.nextFloat() * 12f : 0f;
            // Cruise 25-65 km/h with slow-downs and full stops.
            double phase = (i % 40) / 40.0;
            if (phase > 0.86) {
                p.speedKmh = 0; // red light / junction
            } else {
                double cruise = 28 + 30 * (0.5 + 0.5 * Math.sin(i * 0.22 + seed));
                p.speedKmh = Math.max(0, Math.min(110, (int) Math.round(cruise + rnd.nextGaussian() * 3)));
                if (p.speedKmh < 4) p.speedKmh = 0;
            }
            p.rpm = p.speedKmh == 0 ? 1400 + rnd.nextInt(300)
                    : 2200 + p.speedKmh * 65 + rnd.nextInt(400);
            p.throttlePct = p.speedKmh == 0 ? rnd.nextDouble() * 3.0
                    : Math.min(100.0, 12 + p.speedKmh * 0.9 + rnd.nextGaussian() * 4);
            p.coolantTemp = (int) Math.min(102, 72 + Math.min(i, 120) * 0.2 + rnd.nextGaussian());
            out.add(p);
        }
        return out;
    }

    /** Demo hubs near Haveri district, Karnataka. */
    private static final double[][] HUBS = {
            {14.8520, 75.6010},
            {14.7930, 75.7520},
            {14.9010, 75.6830},
    };

    /**
     * Writes {@code rideCount} demo rides spread over the last two weeks
     * (every fourth one GPS-less) and returns how many were finalized.
     */
    public static int seedDemoRides(Context context, int rideCount) {
        RideDatabaseHelper db = RideDatabaseHelper.getInstance(context);
        Random rnd = new Random(42);
        long now = System.currentTimeMillis();
        double odo = 1234.0 + rnd.nextDouble() * 50.0;
        int saved = 0;
        for (int k = 0; k < rideCount; k++) {
            int spansDaysAgo = rnd.nextInt(14);
            int hour = rnd.nextBoolean() ? 8 + rnd.nextInt(3) : 16 + rnd.nextInt(4);
            long start = now - spansDaysAgo * 86_400_000L;
            start -= (start % 86_400_000L);
            start += hour * 3_600_000L + rnd.nextInt(3_600_000);
            if (start > now - 600_000L) start = now - 3_600_000L;

            int count = 60 + rnd.nextInt(480); // 3 min .. ~27 min
            double[] hub = HUBS[k % HUBS.length];
            boolean withGps = (k % 4 != 3);
            List<TrackPoint> track = generateTrack(1000L + k, start, count,
                    hub[0], hub[1], withGps);

            double distKm = 0.0;
            double fuelL = 0.0;
            int movingSec = 0;
            int maxCoolant = 0;
            TrackPoint prev = null;
            for (TrackPoint p : track) {
                if (prev != null) {
                    double dtHrs = (p.timestamp - prev.timestamp) / 3_600_000.0;
                    distKm += prev.speedKmh * dtHrs;
                    fuelL += (prev.speedKmh > 0 ? (2.0 + prev.speedKmh * 0.045) : 0.25) * dtHrs;
                }
                if (p.speedKmh > 1) movingSec += 3;
                if (p.coolantTemp > maxCoolant) maxCoolant = p.coolantTemp;
                prev = p;
            }
            long end = track.get(track.size() - 1).timestamp;
            long id = db.startNewRide(start, odo);
            if (id <= 0) continue;
            for (TrackPoint p : track) {
                db.insertPoint(id, p.timestamp, p.latitude, p.longitude, p.hasGps,
                        p.accuracyM, p.speedKmh, p.rpm, p.throttlePct, p.coolantTemp);
            }
            if (db.finalizeRide(id, end, distKm, movingSec, maxCoolant,
                    odo + distKm, fuelL)) {
                saved++;
            }
            odo += distKm + rnd.nextDouble() * 8.0;
        }
        return saved;
    }
}
