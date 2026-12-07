package com.xsr.companion.ui;

import android.app.Dialog;
import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.google.android.material.button.MaterialButtonToggleGroup;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.progressindicator.LinearProgressIndicator;
import com.xsr.companion.R;
import com.xsr.companion.data.RideDatabaseHelper;
import com.xsr.companion.settings.SettingsManager;
import com.xsr.companion.settings.Units;

import java.io.File;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Ride details as an expandable Material 3 bottom sheet: TopAppBar with
 * share/overflow actions, tappable route preview, hero metrics, a
 * Speed/RPM telemetry chart and grouped tonal stat cards.
 */
public class RideDetailDialogFragment extends BottomSheetDialogFragment {

    public static final String RESULT_KEY = "ride_changed";
    private static final String ARG_ID = "ride_id";

    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private SettingsManager settings;
    private RideDatabaseHelper db;
    private RideDatabaseHelper.RideSummary ride;
    private boolean hasGpsPoints;

    public static RideDetailDialogFragment newInstance(long rideId) {
        RideDetailDialogFragment f = new RideDetailDialogFragment();
        Bundle args = new Bundle();
        args.putLong(ARG_ID, rideId);
        f.setArguments(args);
        return f;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.dialog_ride_detail, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        settings = SettingsManager.get(requireContext());
        db = RideDatabaseHelper.getInstance(requireContext());

        long rideId = getArguments() != null ? getArguments().getLong(ARG_ID, -1) : -1;

        MaterialToolbar toolbar = view.findViewById(R.id.detailToolbar);
        toolbar.setNavigationIcon(R.drawable.ic_arrow_back);
        toolbar.setNavigationOnClickListener(v -> dismiss());
        toolbar.inflateMenu(R.menu.ride_detail_menu);
        toolbar.setOnMenuItemClickListener(item -> {
            if (item.getItemId() == R.id.action_share_gpx) {
                shareRide();
                return true;
            }
            if (item.getItemId() == R.id.action_delete_ride) {
                confirmDelete();
                return true;
            }
            return false;
        });

        view.findViewById(R.id.routePreviewCard).setOnClickListener(v -> openRouteMap());

        MaterialButtonToggleGroup chartGroup = view.findViewById(R.id.chartModeGroup);
        chartGroup.check(R.id.btnChartSpeed);
        RideChartView chart = view.findViewById(R.id.chartSpeed);
        chartGroup.addOnButtonCheckedListener((group, checkedId, isChecked) -> {
            if (!isChecked) return;
            chart.setMode(checkedId == R.id.btnChartRpm
                    ? RideChartView.Mode.RPM : RideChartView.Mode.SPEED);
        });

        io.execute(() -> {
            RideDatabaseHelper.RideSummary summary = db.getRide(rideId);
            List<RideDatabaseHelper.RidePoint> points = db.getPointsForRide(rideId);
            if (!isAdded()) return;
            requireActivity().runOnUiThread(() -> render(view, summary, points));
        });
    }

    @Override
    public void onStart() {
        super.onStart();
        Dialog dialog = getDialog();
        if (dialog instanceof BottomSheetDialog) {
            BottomSheetDialog sheet = (BottomSheetDialog) dialog;
            sheet.getBehavior().setSkipCollapsed(true);
            sheet.getBehavior().setState(
                    com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_EXPANDED);
        }
    }

    /** "Morning Ride" / "Afternoon Ride" / "Evening Ride" / "Night Ride". */
    static String timeOfDayLabel(long startMs) {
        Calendar cal = Calendar.getInstance();
        cal.setTimeInMillis(startMs);
        int hour = cal.get(Calendar.HOUR_OF_DAY);
        if (hour >= 5 && hour < 12) return "Morning Ride";
        if (hour >= 12 && hour < 17) return "Afternoon Ride";
        if (hour >= 17 && hour < 21) return "Evening Ride";
        return "Night Ride";
    }

    private void render(View view, RideDatabaseHelper.RideSummary summary,
                        List<RideDatabaseHelper.RidePoint> points) {
        if (!isAdded() || summary == null) return;
        ride = summary;

        int gpsCount = 0;
        double maxThrottle = 0;
        hasGpsPoints = false;
        if (points != null) {
            for (RideDatabaseHelper.RidePoint p : points) {
                if (p.hasGps) { hasGpsPoints = true; gpsCount++; }
                if (p.throttlePct > maxThrottle) maxThrottle = p.throttlePct;
            }
        }

        ((TextView) view.findViewById(R.id.tvDetailDate))
                .setText(timeOfDayLabel(summary.startTime));
        ((TextView) view.findViewById(R.id.tvDetailSubtitle))
                .setText(summary.getFormattedDate());

        RoutePreviewView preview = view.findViewById(R.id.routePreview);
        preview.setPoints(points);
        View badge = view.findViewById(R.id.tvFullMapBadge);
        badge.setVisibility(hasGpsPoints ? View.VISIBLE : View.GONE);
        View previewCard = view.findViewById(R.id.routePreviewCard);
        previewCard.setAlpha(hasGpsPoints ? 1f : 0.55f);

        RideChartView chart = view.findViewById(R.id.chartSpeed);
        chart.setTimeRange(summary.startTime, summary.endTime);
        chart.setPoints(downsample(points, 600));

        // Hero strip: distance / moving time / mileage, no duplication below.
        LinearLayout hero = view.findViewById(R.id.heroContainer);
        hero.removeAllViews();
        addHeroMetric(hero, "Distance", Units.distance(settings, summary.distanceKm),
                formatOdometerRange(summary.startOdoKm, summary.endOdoKm));
        addHeroMetric(hero, "Moving time", summary.getFormattedMovingTime(),
                summary.getFormattedDuration() + " total");
        addHeroMetric(hero, "Mileage", Units.mileage(settings, summary.avgMileageKmL),
                Units.fuel(settings, summary.fuelUsedL) + " used");

        LinearLayout container = view.findViewById(R.id.statsContainer);
        container.removeAllViews();

        // Speed & RPM side by side: peak emphasized, avg muted, ratio bar.
        LinearLayout dualCard = addCard(container, R.string.section_pace, R.drawable.ic_speed,
                R.color.surface_container_low);
        LinearLayout dualRow = new LinearLayout(requireContext());
        dualRow.setOrientation(LinearLayout.HORIZONTAL);
        dualCard.addView(dualRow);
        addDualColumn(dualRow, "Speed",
                Units.speed(settings, summary.topSpeedKmh),
                "avg " + Units.speed(settings, summary.avgSpeedKmh),
                summary.topSpeedKmh > 0
                        ? summary.avgSpeedKmh / summary.topSpeedKmh : 0);
        addDualColumn(dualRow, "RPM",
                String.format(Locale.getDefault(), "%,d", summary.maxRpm),
                "avg " + String.format(Locale.getDefault(), "%,d", summary.avgRpm),
                summary.maxRpm > 0 ? (double) summary.avgRpm / summary.maxRpm : 0);

        // Coolant health with semantic status.
        LinearLayout healthCard = addCard(container, R.string.section_engine,
                R.drawable.ic_temp, R.color.surface_container_high);
        LinearLayout healthRow = new LinearLayout(requireContext());
        healthRow.setOrientation(LinearLayout.HORIZONTAL);
        healthRow.setGravity(android.view.Gravity.CENTER_VERTICAL);
        healthCard.addView(healthRow);
        TextView coolantValue = new TextView(requireContext());
        coolantValue.setText(Units.temp(settings, summary.maxCoolant));
        coolantValue.setTextAppearance(R.style.TextAppearance_Xsr_Metric);
        coolantValue.setTextSize(20);
        coolantValue.setFontFeatureSettings("tnum");
        healthRow.addView(coolantValue, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView status = new TextView(requireContext());
        int statusColor;
        String statusText;
        if (summary.maxCoolant >= 105) {
            statusText = "● Hot";
            statusColor = R.color.accent_red;
        } else if (summary.maxCoolant >= 90) {
            statusText = "● Warm";
            statusColor = R.color.accent_amber;
        } else {
            statusText = "● Normal";
            statusColor = R.color.accent_green;
        }
        status.setText(statusText);
        status.setTextColor(ContextCompat.getColor(requireContext(), statusColor));
        status.setTextSize(13);
        healthRow.addView(status);

        // Remaining ride facts not shown in the hero strip.
        LinearLayout rideCard = addCard(container, R.string.section_bike,
                R.drawable.ic_route, R.color.surface_container_low);
        addCardRow(rideCard, "GPS points",
                String.format(Locale.getDefault(), "%,d", gpsCount));
        addCardRow(rideCard, "Max throttle",
                String.format(Locale.getDefault(), "%.0f%%", maxThrottle));
        if (summary.notes != null && !summary.notes.trim().isEmpty()) {
            addCardRow(rideCard, "Notes", summary.notes);
        }
    }

    private void addHeroMetric(LinearLayout container, String label, String value, String sub) {
        LinearLayout tile = (LinearLayout) LayoutInflater.from(container.getContext())
                .inflate(R.layout.item_hero_metric, container, false);
        TextView valueView = tile.findViewById(R.id.tvHeroValue);
        valueView.setText(value);
        valueView.setFontFeatureSettings("tnum");
        ((TextView) tile.findViewById(R.id.tvHeroLabel)).setText(label);
        ((TextView) tile.findViewById(R.id.tvHeroSub)).setText(sub);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        if (container.getChildCount() > 0) lp.setMarginStart(dp(6));
        container.addView(tile, lp);
    }

    /** Tonal card with an icon + section title; returns its content column. */
    private LinearLayout addCard(LinearLayout container, int titleRes, int iconRes, int bgRes) {
        MaterialCardView card = new MaterialCardView(requireContext());
        card.setCardBackgroundColor(ContextCompat.getColor(requireContext(), bgRes));
        card.setRadius(dp(16));
        card.setStrokeWidth(0);
        LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        cardLp.topMargin = dp(12);
        container.addView(card, cardLp);

        LinearLayout inner = new LinearLayout(requireContext());
        inner.setOrientation(LinearLayout.VERTICAL);
        inner.setPadding(dp(14), dp(12), dp(14), dp(14));
        card.addView(inner);

        LinearLayout header = new LinearLayout(requireContext());
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(android.view.Gravity.CENTER_VERTICAL);
        ImageView icon = new ImageView(requireContext());
        icon.setImageResource(iconRes);
        icon.setColorFilter(ContextCompat.getColor(requireContext(), R.color.primary));
        header.addView(icon, new LinearLayout.LayoutParams(dp(18), dp(18)));
        TextView title = new TextView(requireContext());
        title.setText(titleRes);
        title.setTextAppearance(R.style.TextAppearance_Xsr_SectionLabel);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        titleLp.setMarginStart(dp(8));
        header.addView(title, titleLp);
        inner.addView(header);
        return inner;
    }

    private void addDualColumn(LinearLayout row, String label, String peak,
                               String avg, double ratio) {
        LinearLayout col = new LinearLayout(requireContext());
        col.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams colLp = new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        if (row.getChildCount() > 0) colLp.setMarginStart(dp(12));
        row.addView(col, colLp);

        TextView labelView = new TextView(requireContext());
        labelView.setText(label);
        labelView.setTextAppearance(R.style.TextAppearance_Xsr_Label);
        col.addView(labelView);

        TextView peakView = new TextView(requireContext());
        peakView.setText(peak);
        peakView.setTextAppearance(R.style.TextAppearance_Xsr_Metric);
        peakView.setTextSize(20);
        peakView.setFontFeatureSettings("tnum");
        col.addView(peakView);

        TextView avgView = new TextView(requireContext());
        avgView.setText(avg);
        avgView.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_muted));
        avgView.setTextSize(12);
        col.addView(avgView);

        LinearProgressIndicator bar = new LinearProgressIndicator(requireContext());
        bar.setMax(100);
        bar.setProgress((int) Math.round(Math.max(0, Math.min(1, ratio)) * 100));
        bar.setIndicatorColor(ContextCompat.getColor(requireContext(), R.color.primary));
        bar.setTrackColor(ContextCompat.getColor(requireContext(), R.color.outline_variant));
        LinearLayout.LayoutParams barLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(4));
        barLp.topMargin = dp(6);
        col.addView(bar, barLp);
    }

    private void addCardRow(LinearLayout card, String label, String value) {
        LinearLayout row = new LinearLayout(requireContext());
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        rowLp.topMargin = dp(8);
        card.addView(row, rowLp);
        TextView labelView = new TextView(requireContext());
        labelView.setText(label);
        labelView.setTextAppearance(R.style.TextAppearance_Xsr_Label);
        row.addView(labelView, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView valueView = new TextView(requireContext());
        valueView.setText(value);
        valueView.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_primary));
        valueView.setTextSize(14);
        valueView.setFontFeatureSettings("tnum");
        row.addView(valueView);
    }

    private String formatOdometerRange(double startKm, double endKm) {
        if (settings.isImperial()) {
            return String.format(Locale.getDefault(), "%,.0f → %,.0f mi",
                    startKm * Units.KM_TO_MI, endKm * Units.KM_TO_MI);
        }
        return String.format(Locale.getDefault(), "%,.0f → %,.0f km", startKm, endKm);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private List<RideDatabaseHelper.RidePoint> downsample(List<RideDatabaseHelper.RidePoint> points,
                                                          int max) {
        if (points == null || points.size() <= max) return points == null ? new ArrayList<>() : points;
        List<RideDatabaseHelper.RidePoint> out = new ArrayList<>(max);
        int step = (int) Math.ceil(points.size() / (double) max);
        for (int i = 0; i < points.size(); i += step) out.add(points.get(i));
        RideDatabaseHelper.RidePoint last = points.get(points.size() - 1);
        if (out.isEmpty() || out.get(out.size() - 1) != last) out.add(last);
        return out;
    }

    private void shareRide() {
        if (ride == null) return;
        if (ride.gpxPath == null) {
            Toast.makeText(requireContext(), "No GPX file for this ride", Toast.LENGTH_SHORT).show();
            return;
        }
        File file = new File(ride.gpxPath);
        if (!file.exists()) {
            Toast.makeText(requireContext(), "GPX file missing", Toast.LENGTH_SHORT).show();
            return;
        }
        ExportUtils.shareFile(requireContext(), file, "application/gpx+xml",
                "RideSync — " + ride.getFormattedDate());
    }

    private void openRouteMap() {
        if (ride == null) return;
        if (!hasGpsPoints) {
            Toast.makeText(requireContext(), R.string.map_no_route, Toast.LENGTH_SHORT).show();
            return;
        }
        Intent intent = new Intent(requireContext(), RideMapActivity.class);
        intent.putExtra(RideMapActivity.EXTRA_RIDE_ID, ride.id);
        startActivity(intent);
    }

    private void confirmDelete() {
        if (ride == null) return;
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Delete ride?")
                .setMessage("This removes the ride, its GPS points and the GPX file. It cannot be undone.")
                .setNegativeButton(R.string.action_cancel, null)
                .setPositiveButton(R.string.action_delete, (dialog, which) -> {
                    io.execute(() -> {
                        db.deleteRide(ride.id);
                        if (!isAdded()) return;
                        requireActivity().runOnUiThread(() -> {
                            Bundle result = new Bundle();
                            result.putBoolean("changed", true);
                            getParentFragmentManager().setFragmentResult(RESULT_KEY, result);
                            dismissAllowingStateLoss();
                        });
                    });
                })
                .show();
    }

    @Override
    public void onDestroy() {
        io.shutdownNow();
        super.onDestroy();
    }
}
