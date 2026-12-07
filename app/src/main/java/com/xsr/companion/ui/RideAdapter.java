package com.xsr.companion.ui;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.xsr.companion.R;
import com.xsr.companion.data.RideDatabaseHelper;
import com.xsr.companion.settings.SettingsManager;
import com.xsr.companion.settings.Units;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

public class RideAdapter extends RecyclerView.Adapter<RideAdapter.RideViewHolder> {

    public interface Listener {
        void onRideClick(RideDatabaseHelper.RideSummary ride);
        void onRideLongClick(RideDatabaseHelper.RideSummary ride);
        void onSelectionChanged(int count);
    }

    private final List<RideDatabaseHelper.RideSummary> rides = new ArrayList<>();
    private final Set<Long> selectedIds = new LinkedHashSet<>();
    private boolean selectionMode = false;
    private final SettingsManager settings;
    private final Listener listener;

    public RideAdapter(SettingsManager settings, Listener listener) {
        this.settings = settings;
        this.listener = listener;
    }

    public void submit(List<RideDatabaseHelper.RideSummary> newRides) {
        rides.clear();
        if (newRides != null) rides.addAll(newRides);
        // Drop selections for rows that no longer exist (e.g. merged away).
        boolean changed = false;
        java.util.Iterator<Long> it = selectedIds.iterator();
        while (it.hasNext()) {
            long id = it.next();
            boolean found = false;
            for (RideDatabaseHelper.RideSummary r : rides) {
                if (r.id == id) { found = true; break; }
            }
            if (!found) { it.remove(); changed = true; }
        }
        if (selectedIds.isEmpty() && selectionMode) setSelectionMode(false);
        else if (changed) notifySelectionChanged();
        notifyDataSetChanged();
    }

    public boolean isSelectionMode() {
        return selectionMode;
    }

    public void setSelectionMode(boolean enabled) {
        if (selectionMode == enabled) return;
        selectionMode = enabled;
        if (!enabled) selectedIds.clear();
        notifyDataSetChanged();
        notifySelectionChanged();
    }

    public void toggleSelection(long rideId) {
        if (!selectionMode) return;
        if (!selectedIds.add(rideId)) selectedIds.remove(rideId);
        if (selectedIds.isEmpty()) {
            // Last one deselected: leave selection mode entirely.
            setSelectionMode(false);
            return;
        }
        notifyDataSetChanged();
        notifySelectionChanged();
    }

    public List<Long> getSelectedIds() {
        return new ArrayList<>(selectedIds);
    }

    private void notifySelectionChanged() {
        if (listener != null) listener.onSelectionChanged(selectedIds.size());
    }

    @NonNull
    @Override
    public RideViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_ride, parent, false);
        return new RideViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull RideViewHolder holder, int position) {
        RideDatabaseHelper.RideSummary ride = rides.get(position);
        holder.date.setText(ride.getFormattedDate());
        holder.distance.setText(Units.distance(settings, ride.distanceKm));
        holder.duration.setText(ride.getFormattedMovingTime());
        holder.top.setText("top " + Units.speed(settings, ride.topSpeedKmh));
        holder.check.setVisibility(selectionMode ? View.VISIBLE : View.GONE);
        holder.check.setChecked(selectedIds.contains(ride.id));
        holder.itemView.setOnClickListener(v -> {
            if (listener == null) return;
            if (selectionMode) toggleSelection(ride.id);
            else listener.onRideClick(ride);
        });
        holder.itemView.setOnLongClickListener(v -> {
            if (listener != null && !selectionMode) listener.onRideLongClick(ride);
            return true;
        });
    }

    @Override
    public int getItemCount() {
        return rides.size();
    }

    static class RideViewHolder extends RecyclerView.ViewHolder {
        final TextView date;
        final TextView distance;
        final TextView duration;
        final TextView top;
        final CheckBox check;

        RideViewHolder(@NonNull View itemView) {
            super(itemView);
            date = itemView.findViewById(R.id.tvRideDate);
            distance = itemView.findViewById(R.id.tvRideDistance);
            duration = itemView.findViewById(R.id.tvRideDuration);
            top = itemView.findViewById(R.id.tvRideTop);
            check = itemView.findViewById(R.id.cbSelect);
        }
    }
}
