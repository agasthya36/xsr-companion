package com.xsr.companion.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.Nullable;

import com.xsr.companion.data.RideDatabaseHelper;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Speed / RPM over time. The X domain is the ride summary's start/end (set
 * via {@link #setTimeRange}), so the axis end matches the displayed total
 * duration instead of the first/last sample span. Telemetry gaps break the
 * line instead of drawing a solid diagonal across them.
 */
public class RideChartView extends View {

    public enum Mode { SPEED, RPM }

    private final List<RideDatabaseHelper.RidePoint> points = new ArrayList<>();
    private Mode mode = Mode.SPEED;
    private long rangeStartMs = 0L;
    private long rangeEndMs = 0L;

    private final Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint peakPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    public RideChartView(Context context) {
        super(context);
        init(context);
    }

    public RideChartView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init(context);
    }

    public RideChartView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init(context);
    }

    private void init(Context context) {
        float density = context.getResources().getDisplayMetrics().density;
        linePaint.setStyle(Paint.Style.STROKE);
        linePaint.setStrokeWidth(2.4f * density);
        linePaint.setStrokeCap(Paint.Cap.ROUND);
        linePaint.setStrokeJoin(Paint.Join.ROUND);
        linePaint.setColor(0xFF4D8DFF);

        fillPaint.setStyle(Paint.Style.FILL);

        gridPaint.setStyle(Paint.Style.STROKE);
        gridPaint.setStrokeWidth(1f * density);
        gridPaint.setColor(0xFF2C3748);
        gridPaint.setPathEffect(new DashPathEffect(
                new float[]{5f * density, 5f * density}, 0));

        textPaint.setColor(0xFF6C7A90);
        textPaint.setTextSize(10f * density);

        peakPaint.setStyle(Paint.Style.FILL);
        peakPaint.setColor(0xFF4D8DFF);
    }

    public void setPoints(List<RideDatabaseHelper.RidePoint> newPoints) {
        points.clear();
        if (newPoints != null) points.addAll(newPoints);
        invalidate();
    }

    public void setMode(Mode newMode) {
        if (newMode == null || newMode == mode) return;
        mode = newMode;
        invalidate();
    }

    public Mode getMode() {
        return mode;
    }

    /** Summary-driven time domain; 0/0 falls back to first/last sample. */
    public void setTimeRange(long startMs, long endMs) {
        rangeStartMs = startMs;
        rangeEndMs = endMs;
        invalidate();
    }

    // -- Pure helpers (unit-tested) ---------------------------------------

    /** A gap is a delta beyond 3x the median interval and at least 15 s. */
    public static boolean isGap(long dtMs, long medianMs) {
        return dtMs > Math.max(15_000L, medianMs * 3L);
    }

    public static long medianIntervalMs(long[] timestamps) {
        if (timestamps == null || timestamps.length < 2) return 0L;
        List<Long> intervals = new ArrayList<>();
        for (int i = 1; i < timestamps.length; i++) {
            long dt = timestamps[i] - timestamps[i - 1];
            if (dt > 0) intervals.add(dt);
        }
        if (intervals.isEmpty()) return 0L;
        java.util.Collections.sort(intervals);
        return intervals.get(intervals.size() / 2);
    }

    /** Axis ceiling: value rounded up to the next step, at least the floor. */
    public static int axisMaxFor(int maxValue, int step, int floor) {
        if (maxValue <= 0) return floor;
        return Math.max(floor, ((maxValue + step - 1) / step) * step);
    }

    public static String formatDurationMs(long millis) {
        long secs = Math.max(0, millis / 1000);
        long mins = secs / 60;
        if (mins >= 60) {
            return String.format(Locale.getDefault(), "%dh %02dm", mins / 60, mins % 60);
        }
        return String.format(Locale.getDefault(), "%dm %02ds", mins, secs % 60);
    }

    // -- Drawing ------------------------------------------------------------

    private int valueOf(RideDatabaseHelper.RidePoint p) {
        return mode == Mode.RPM ? p.rpm : p.speedKmh;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int width = getWidth();
        int height = getHeight();
        if (width <= 0 || height <= 0) return;
        float density = getResources().getDisplayMetrics().density;

        float padLeft = getPaddingLeft() + 34f * density;
        float padRight = getPaddingRight() + 8f * density;
        float padTop = getPaddingTop() + 18f * density;
        float padBottom = getPaddingBottom() + 16f * density;
        float plotW = width - padLeft - padRight;
        float plotH = height - padTop - padBottom;
        if (plotW <= 0 || plotH <= 0) return;

        if (points.size() < 2) {
            textPaint.setTextAlign(Paint.Align.CENTER);
            canvas.drawText("Not enough samples for a chart",
                    padLeft + plotW / 2f, padTop + plotH / 2f, textPaint);
            return;
        }

        long startMs = rangeStartMs;
        long endMs = rangeEndMs;
        if (endMs <= startMs) {
            startMs = Long.MAX_VALUE;
            endMs = Long.MIN_VALUE;
            for (RideDatabaseHelper.RidePoint p : points) {
                startMs = Math.min(startMs, p.timestamp);
                endMs = Math.max(endMs, p.timestamp);
            }
            if (endMs <= startMs) endMs = startMs + 1000L;
        }

        int maxValue = 0;
        int peakIdx = -1;
        for (int i = 0; i < points.size(); i++) {
            int v = valueOf(points.get(i));
            if (v > maxValue) { maxValue = v; peakIdx = i; }
        }
        int axisMax = mode == Mode.RPM
                ? axisMaxFor(maxValue, 1000, 3000)
                : axisMaxFor(maxValue, 10, 20);

        // Dashed gridlines with Y labels (0 / mid / max).
        textPaint.setTextAlign(Paint.Align.RIGHT);
        for (int g = 0; g <= 2; g++) {
            float y = padTop + plotH - plotH * g / 2f;
            canvas.drawLine(padLeft, y, padLeft + plotW, y, gridPaint);
            String label = mode == Mode.RPM
                    ? String.format(Locale.getDefault(), "%,d", axisMax * g / 2)
                    : (axisMax * g / 2) + "";
            canvas.drawText(label, padLeft - 5f * density, y + 3f * density, textPaint);
        }
        textPaint.setTextAlign(Paint.Align.LEFT);
        canvas.drawText(mode == Mode.RPM ? "rpm" : "km/h",
                padLeft, padTop - 6f * density, textPaint);

        long[] ts = new long[points.size()];
        for (int i = 0; i < points.size(); i++) ts[i] = points.get(i).timestamp;
        long median = medianIntervalMs(ts);

        // Draw per-segment so gaps break both line and fill.
        List<float[]> segment = new ArrayList<>();
        for (int i = 0; i < points.size(); i++) {
            RideDatabaseHelper.RidePoint p = points.get(i);
            if (i > 0 && isGap(p.timestamp - points.get(i - 1).timestamp, median)) {
                drawSegment(canvas, segment, padLeft, padTop, plotH);
                segment = new ArrayList<>();
            }
            float frac = (float) (p.timestamp - startMs) / Math.max(1f, (float) (endMs - startMs));
            frac = Math.max(0f, Math.min(1f, frac));
            float x = padLeft + plotW * frac;
            float y = padTop + plotH - plotH * (Math.min(valueOf(p), axisMax) / (float) axisMax);
            segment.add(new float[]{x, y});
        }
        drawSegment(canvas, segment, padLeft, padTop, plotH);

        // Peak dot + callout.
        if (peakIdx >= 0) {
            RideDatabaseHelper.RidePoint peak = points.get(peakIdx);
            float frac = (float) (peak.timestamp - startMs) / Math.max(1f, (float) (endMs - startMs));
            frac = Math.max(0f, Math.min(1f, frac));
            float x = padLeft + plotW * frac;
            float y = padTop + plotH - plotH * (Math.min(valueOf(peak), axisMax) / (float) axisMax);
            peakPaint.setColor(0xFFFFFFFF);
            canvas.drawCircle(x, y, 4.5f * density, peakPaint);
            peakPaint.setColor(0xFF4D8DFF);
            canvas.drawCircle(x, y, 3.2f * density, peakPaint);
            String callout = mode == Mode.RPM
                    ? String.format(Locale.getDefault(), "%,d rpm", valueOf(peak))
                    : valueOf(peak) + " km/h";
            textPaint.setTextAlign(x > padLeft + plotW * 0.7f
                    ? Paint.Align.RIGHT : Paint.Align.LEFT);
            canvas.drawText(callout, x + (textPaint.getTextAlign() == Paint.Align.RIGHT
                    ? -6f * density : 6f * density), Math.max(padTop, y - 6f * density), textPaint);
        }

        // X axis: 0 and the summary duration (aligned with the header total).
        textPaint.setTextAlign(Paint.Align.LEFT);
        canvas.drawText("0", padLeft, height - 3f * density, textPaint);
        textPaint.setTextAlign(Paint.Align.RIGHT);
        canvas.drawText(formatDurationMs(endMs - startMs),
                padLeft + plotW, height - 3f * density, textPaint);
    }

    private void drawSegment(Canvas canvas, List<float[]> seg,
                             float padLeft, float padTop, float plotH) {
        if (seg.size() < 2) return;
        Path line = new Path();
        line.moveTo(seg.get(0)[0], seg.get(0)[1]);
        for (int i = 1; i < seg.size(); i++) line.lineTo(seg.get(i)[0], seg.get(i)[1]);

        Path fill = new Path(line);
        fill.lineTo(seg.get(seg.size() - 1)[0], padTop + plotH);
        fill.lineTo(seg.get(0)[0], padTop + plotH);
        fill.close();
        fillPaint.setShader(new LinearGradient(0, padTop, 0, padTop + plotH,
                0x4D4D8DFF, 0x004D8DFF, Shader.TileMode.CLAMP));
        canvas.drawPath(fill, fillPaint);
        canvas.drawPath(line, linePaint);
    }
}
