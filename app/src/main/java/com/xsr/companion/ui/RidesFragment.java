package com.xsr.companion.ui;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;
import com.xsr.companion.R;
import com.xsr.companion.data.RideDatabaseHelper;
import com.xsr.companion.settings.SettingsManager;
import com.xsr.companion.settings.Units;

import java.io.File;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class RidesFragment extends BaseFragment {

    private RideDatabaseHelper db;
    private SettingsManager settings;
    private RideAdapter adapter;
    private RecyclerView recycler;
    private View tvEmpty;
    private View mergeBar;
    private MaterialButton btnMerge;
    private TextView tvTotalDistance, tvRideCount, tvTopSpeed, tvTotalTime, tvAvgMileage;

    private long lastLoadMs = 0L;
    private final ExecutorService io = Executors.newSingleThreadExecutor();

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_rides, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        db = RideDatabaseHelper.getInstance(requireContext());
        settings = SettingsManager.get(requireContext());

        tvEmpty = view.findViewById(R.id.tvEmpty);
        tvTotalDistance = view.findViewById(R.id.tvTotalDistance);
        tvRideCount = view.findViewById(R.id.tvRideCount);
        tvTopSpeed = view.findViewById(R.id.tvTopSpeed);
        tvTotalTime = view.findViewById(R.id.tvTotalTime);
        tvAvgMileage = view.findViewById(R.id.tvAvgMileage);

        recycler = view.findViewById(R.id.recyclerRides);
        recycler.setLayoutManager(new LinearLayoutManager(requireContext()));
        adapter = new RideAdapter(settings, new RideAdapter.Listener() {
            @Override
            public void onRideClick(RideDatabaseHelper.RideSummary ride) {
                RideDetailDialogFragment.newInstance(ride.id)
                        .show(getParentFragmentManager(), "ride_detail");
            }

            @Override
            public void onRideLongClick(RideDatabaseHelper.RideSummary ride) {
                // Long-press enters merge selection: the pressed ride is
                // pre-selected so two taps merge a split pair.
                adapter.setSelectionMode(true);
                adapter.toggleSelection(ride.id);
                updateMergeBar();
            }

            @Override
            public void onSelectionChanged(int count) {
                // No auto-exit here: deselecting the last ride exits via
                // toggleSelection, and exiting on every zero-count would kill
                // selection mode the moment it opens (long-press pre-selects
                // before this callback fires).
                updateMergeBar();
            }
        });
        recycler.setAdapter(adapter);

        mergeBar = view.findViewById(R.id.mergeBar);
        btnMerge = view.findViewById(R.id.btnMerge);
        btnMerge.setOnClickListener(v -> mergeSelected());
        view.findViewById(R.id.btnCancelMerge).setOnClickListener(v -> {
            adapter.setSelectionMode(false);
            updateMergeBar();
        });

        view.findViewById(R.id.btnExportAll).setOnClickListener(v -> exportEverything());

        getParentFragmentManager().setFragmentResultListener(
                RideDetailDialogFragment.RESULT_KEY, getViewLifecycleOwner(), (key, bundle) -> refresh());

        refresh();
    }

    @Override
    protected void onTick() {
        long now = System.currentTimeMillis();
        if (now - lastLoadMs >= 10_000L) refresh();
    }

    public void openRide(long rideId) {
        if (!isAdded()) return;
        RideDetailDialogFragment.newInstance(rideId)
                .show(getParentFragmentManager(), "ride_detail");
    }

    private void refresh() {
        if (!isAdded()) return;
        lastLoadMs = System.currentTimeMillis();

        List<RideDatabaseHelper.RideSummary> rides = db.getRecentRides(300);
        adapter.submit(rides);
        tvEmpty.setVisibility(rides.isEmpty() ? View.VISIBLE : View.GONE);
        recycler.setVisibility(rides.isEmpty() ? View.GONE : View.VISIBLE);

        RideDatabaseHelper.AggregateStats stats = db.getAggregateStats();
        tvTotalDistance.setText(Units.distance(settings, stats.totalDistanceKm));
        tvRideCount.setText(String.valueOf(stats.totalRidesCount));
        tvTopSpeed.setText(stats.lifetimeTopSpeedKmh > 0
                ? Units.speed(settings, stats.lifetimeTopSpeedKmh) : "--");
        tvTotalTime.setText(formatDuration(stats.totalMovingSec > 0
                ? stats.totalMovingSec : stats.totalDurationSec));
        tvAvgMileage.setText(stats.overallAvgMileageKmL > 0.5
                ? Units.mileage(settings, stats.overallAvgMileageKmL) : "--");
    }

    private void updateMergeBar() {
        if (!isAdded()) return;
        boolean selecting = adapter != null && adapter.isSelectionMode();
        mergeBar.setVisibility(selecting ? View.VISIBLE : View.GONE);
        if (selecting) {
            int n = adapter.getSelectedIds().size();
            btnMerge.setText(getString(R.string.merge_rides_n, n));
            btnMerge.setEnabled(n >= 2);
        }
    }

    private void mergeSelected() {
        List<Long> ids = adapter.getSelectedIds();
        if (ids.size() < 2) {
            Toast.makeText(requireContext(),
                    getString(R.string.merge_need_two), Toast.LENGTH_SHORT).show();
            return;
        }
        Toast.makeText(requireContext(),
                getString(R.string.merging_rides), Toast.LENGTH_SHORT).show();
        io.execute(() -> {
            long survivor = db.mergeRides(ids);
            if (!isAdded()) return;
            requireActivity().runOnUiThread(() -> {
                if (survivor > 0) {
                    Toast.makeText(requireContext(), getString(
                            R.string.merged_rides_n, ids.size()), Toast.LENGTH_LONG).show();
                } else {
                    Toast.makeText(requireContext(),
                            getString(R.string.merge_failed), Toast.LENGTH_LONG).show();
                }
                adapter.setSelectionMode(false);
                updateMergeBar();
                refresh();
            });
        });
    }

    private void exportEverything() {
        Toast.makeText(requireContext(), "Preparing export…", Toast.LENGTH_SHORT).show();
        io.execute(() -> {
            File zip = db.exportEverything();
            if (!isAdded()) return;
            requireActivity().runOnUiThread(() -> {
                if (zip == null) {
                    Toast.makeText(requireContext(), "Export failed", Toast.LENGTH_SHORT).show();
                } else {
                    ExportUtils.shareFile(requireContext(), zip, "application/zip",
                            "RideSync export");
                }
            });
        });
    }

    private static String formatDuration(int seconds) {
        if (seconds <= 0) return "--";
        int mins = seconds / 60;
        if (mins >= 60) {
            return String.format(Locale.getDefault(), "%dh %02dm", mins / 60, mins % 60);
        }
        return String.format(Locale.getDefault(), "%dm", mins);
    }

    @Override
    public void onDestroy() {
        io.shutdownNow();
        super.onDestroy();
    }
}
