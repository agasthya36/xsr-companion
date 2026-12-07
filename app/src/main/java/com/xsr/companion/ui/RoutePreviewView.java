package com.xsr.companion.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.Nullable;

import com.xsr.companion.data.RideDatabaseHelper;

import java.util.ArrayList;
import java.util.List;

/**
 * Non-interactive route preview: normalized GPS polyline on a dark canvas.
 * The card hosting it handles clicks to the full map.
 */
public class RoutePreviewView extends View {

    private final List<RideDatabaseHelper.RidePoint> gpsPoints = new ArrayList<>();
    private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    public RoutePreviewView(Context context) {
        super(context);
        init(context);
    }

    public RoutePreviewView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init(context);
    }

    public RoutePreviewView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init(context);
    }

    private void init(Context context) {
        float d = context.getResources().getDisplayMetrics().density;
        bgPaint.setColor(0xFF0B111A);
        gridPaint.setColor(0xFF1A2434);
        gridPaint.setStrokeWidth(1f * d);
        glowPaint.setStyle(Paint.Style.STROKE);
        glowPaint.setStrokeWidth(7f * d);
        glowPaint.setStrokeCap(Paint.Cap.ROUND);
        glowPaint.setStrokeJoin(Paint.Join.ROUND);
        glowPaint.setColor(0x554D8DFF);
        linePaint.setStyle(Paint.Style.STROKE);
        linePaint.setStrokeWidth(3f * d);
        linePaint.setStrokeCap(Paint.Cap.ROUND);
        linePaint.setStrokeJoin(Paint.Join.ROUND);
        linePaint.setColor(0xFF4D8DFF);
        textPaint.setColor(0xFFFFFFFF);
        textPaint.setTextSize(9f * d);
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setFakeBoldText(true);
    }

    public void setPoints(List<RideDatabaseHelper.RidePoint> points) {
        gpsPoints.clear();
        if (points != null) {
            for (RideDatabaseHelper.RidePoint p : points) {
                if (p.hasGps) gpsPoints.add(p);
            }
        }
        invalidate();
    }

    /**
     * Pure normalization: lat/lon pairs to [0,1] x/y (y flipped for screen).
     * A span of zero on an axis maps to 0.5 so single-point routes center.
     */
    public static float[][] normalize(List<double[]> latLon) {
        float[][] out = new float[latLon.size()][2];
        if (latLon.isEmpty()) return out;
        double minLat = Double.MAX_VALUE, maxLat = -Double.MAX_VALUE;
        double minLon = Double.MAX_VALUE, maxLon = -Double.MAX_VALUE;
        for (double[] p : latLon) {
            minLat = Math.min(minLat, p[0]);
            maxLat = Math.max(maxLat, p[0]);
            minLon = Math.min(minLon, p[1]);
            maxLon = Math.max(maxLon, p[1]);
        }
        double latSpan = maxLat - minLat;
        double lonSpan = maxLon - minLon;
        for (int i = 0; i < latLon.size(); i++) {
            double[] p = latLon.get(i);
            float x = lonSpan == 0 ? 0.5f : (float) ((p[1] - minLon) / lonSpan);
            float y = latSpan == 0 ? 0.5f : (float) (1.0 - (p[0] - minLat) / latSpan);
            out[i][0] = x;
            out[i][1] = y;
        }
        return out;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;
        canvas.drawRect(0, 0, w, h, bgPaint);
        float d = getResources().getDisplayMetrics().density;
        for (int i = 1; i < 4; i++) {
            canvas.drawLine(w * i / 4f, 0, w * i / 4f, h, gridPaint);
            canvas.drawLine(0, h * i / 4f, w, h * i / 4f, gridPaint);
        }
        if (gpsPoints.isEmpty()) {
            textPaint.setColor(0xFF6E7C93);
            canvas.drawText("No GPS route", w / 2f, h / 2f, textPaint);
            return;
        }
        List<double[]> latLon = new ArrayList<>(gpsPoints.size());
        for (RideDatabaseHelper.RidePoint p : gpsPoints) {
            latLon.add(new double[]{p.latitude, p.longitude});
        }
        float[][] norm = normalize(latLon);
        float pad = 22f * d;
        float plotW = w - pad * 2;
        float plotH = h - pad * 2;

        android.graphics.Path path = new android.graphics.Path();
        for (int i = 0; i < norm.length; i++) {
            float x = pad + norm[i][0] * plotW;
            float y = pad + norm[i][1] * plotH;
            if (i == 0) path.moveTo(x, y);
            else path.lineTo(x, y);
        }
        canvas.drawPath(path, glowPaint);
        canvas.drawPath(path, linePaint);

        float sx = pad + norm[0][0] * plotW;
        float sy = pad + norm[0][1] * plotH;
        float ex = pad + norm[norm.length - 1][0] * plotW;
        float ey = pad + norm[norm.length - 1][1] * plotH;
        drawMarker(canvas, sx, sy, 0xFF34D399, "S", d);
        drawMarker(canvas, ex, ey, 0xFFF87171, "F", d);
    }

    private void drawMarker(Canvas canvas, float x, float y, int color, String label, float d) {
        dotPaint.setStyle(Paint.Style.FILL);
        dotPaint.setColor(0xFFFFFFFF);
        canvas.drawCircle(x, y, 11f * d, dotPaint);
        dotPaint.setColor(color);
        canvas.drawCircle(x, y, 9f * d, dotPaint);
        textPaint.setColor(0xFFFFFFFF);
        canvas.drawText(label, x, y + 3.2f * d, textPaint);
    }
}
