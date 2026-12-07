package com.xsr.companion.bike;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;

/**
 * Rider-supplied bike photo handling. Photos live in app-private storage
 * (never uploaded anywhere) and are downsampled before display so a 12 MP
 * gallery pick cannot blow up the dashboard.
 */
public final class BikePhoto {

    public static final String FILE_NAME = "bike_photo.jpg";
    /** Long edge, px, used when downsampling for the hero card. */
    public static final int HERO_LONG_EDGE_PX = 1024;

    private BikePhoto() {}

    public static File storedFile(Context context) {
        return new File(context.getFilesDir(), FILE_NAME);
    }

    /**
     * Copies the picked image into app-private storage, re-encoding as
     * JPEG. Returns the absolute path, or null on failure.
     */
    public static String importPhoto(Context context, Uri source) {
        if (context == null || source == null) return null;
        Bitmap full = decodeFull(source, context);
        if (full == null) return null;
        File out = storedFile(context);
        try (OutputStream os = new FileOutputStream(out)) {
            // Re-encode: normalises HEIC/PNG picks and caps the stored size.
            Bitmap scaled = scaleToLongEdge(full, 1600);
            boolean ok = scaled.compress(Bitmap.CompressFormat.JPEG, 85, os);
            if (scaled != full) scaled.recycle();
            full.recycle();
            return ok ? out.getAbsolutePath() : null;
        } catch (Exception e) {
            return null;
        }
    }

    /** Deletes the stored photo, if any. */
    public static void clear(Context context) {
        try {
            File out = storedFile(context);
            if (out.exists()) //noinspection ResultOfMethodCallIgnored
                out.delete();
        } catch (Exception ignored) {}
    }

    /**
     * Decodes {@code path} sampled down so its long edge fits
     * {@code longEdgePx}. Returns null when the file is missing/unreadable.
     */
    public static Bitmap decodeSampled(String path, int longEdgePx) {
        if (path == null || path.isEmpty()) return null;
        File file = new File(path);
        if (!file.exists()) return null;
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(path, bounds);
            int longEdge = Math.max(bounds.outWidth, bounds.outHeight);
            if (longEdge <= 0) return null;
            BitmapFactory.Options opts = new BitmapFactory.Options();
            int sample = 1;
            while (longEdge / (sample * 2) >= longEdgePx) sample *= 2;
            opts.inSampleSize = sample;
            return BitmapFactory.decodeFile(path, opts);
        } catch (Exception e) {
            return null;
        }
    }

    private static Bitmap decodeFull(Uri source, Context context) {
        try (InputStream is = context.getContentResolver().openInputStream(source)) {
            if (is == null) return null;
            return BitmapFactory.decodeStream(is);
        } catch (Exception e) {
            return null;
        }
    }

    private static Bitmap scaleToLongEdge(Bitmap src, int longEdgePx) {
        int longEdge = Math.max(src.getWidth(), src.getHeight());
        if (longEdge <= longEdgePx) return src;
        float scale = longEdgePx / (float) longEdge;
        int w = Math.max(1, Math.round(src.getWidth() * scale));
        int h = Math.max(1, Math.round(src.getHeight() * scale));
        return Bitmap.createScaledBitmap(src, w, h, true);
    }
}
