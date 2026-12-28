package com.xsr.companion.ui;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputType;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.button.MaterialButtonToggleGroup;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.xsr.companion.R;
import com.xsr.companion.bike.BikeProfile;
import com.xsr.companion.data.RideDatabaseHelper;
import com.xsr.companion.maintenance.FuelManager;
import com.xsr.companion.service.XsrBleService;
import com.xsr.companion.settings.SettingsManager;
import com.xsr.companion.settings.Units;
import com.xsr.companion.sync.AuthManager;
import com.xsr.companion.sync.SyncManager;
import com.xsr.companion.sync.SyncScheduler;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import android.widget.LinearLayout;

public class SettingsFragment extends BaseFragment {

    private SettingsManager settings;
    private RideDatabaseHelper db;
    private FuelManager fuelManager;
    private SharedPreferences servicePrefs;

    private MaterialSwitch swAutoConnect, swBackgroundConnect, swRecordRoute, swOverspeed, swCoolant, swLowFuel, swService, swCold;
    private TextView tvPasskey, tvBackgroundLocation, tvBikeName;
    private MaterialButtonToggleGroup gpsModeGroup;
    private MaterialButton btnToggleConnection, btnTankCapacity, btnReserve,
            btnOverspeedLimit, btnCoolantLimit;

    private AuthManager auth;
    private SyncManager sync;
    private LinearLayout groupCloudSignedOut, groupCloudSignedIn;
    private TextView tvCloudEmail, tvCloudLastSync, tvCloudSyncError;
    private MaterialButton btnCloudSignIn, btnCloudSyncNow, btnCloudRestore, btnCloudSignOut;

    private final ExecutorService io = Executors.newSingleThreadExecutor();

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_settings, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        settings = SettingsManager.get(requireContext());
        db = RideDatabaseHelper.getInstance(requireContext());
        fuelManager = new FuelManager(requireContext());
        auth = AuthManager.getInstance(requireContext());
        sync = SyncManager.getInstance(requireContext());
        servicePrefs = requireContext().getSharedPreferences(
                XsrBleService.PREFS_NAME, Context.MODE_PRIVATE);

        swAutoConnect = view.findViewById(R.id.swAutoConnect);
        swBackgroundConnect = view.findViewById(R.id.swBackgroundConnect);
        swRecordRoute = view.findViewById(R.id.swRecordRoute);
        swOverspeed = view.findViewById(R.id.swOverspeed);
        swCoolant = view.findViewById(R.id.swCoolant);
        swLowFuel = view.findViewById(R.id.swLowFuel);
        swService = view.findViewById(R.id.swService);
        swCold = view.findViewById(R.id.swCold);

        tvPasskey = view.findViewById(R.id.tvPasskey);
        tvBikeName = view.findViewById(R.id.tvBikeName);
        tvBackgroundLocation = view.findViewById(R.id.tvBackgroundLocation);
        gpsModeGroup = view.findViewById(R.id.gpsModeGroup);
        btnToggleConnection = view.findViewById(R.id.btnToggleConnection);
        btnTankCapacity = view.findViewById(R.id.btnTankCapacity);
        btnReserve = view.findViewById(R.id.btnReserve);
        btnOverspeedLimit = view.findViewById(R.id.btnOverspeedLimit);
        btnCoolantLimit = view.findViewById(R.id.btnCoolantLimit);

        bindToggles();
        bindConnection(view);
        bindRiding(view);
        bindUnits(view);
        bindFuel();
        bindAlerts();
        bindDataActions(view);
        bindCloudBackup(view);

        refreshValues();
    }

    @Override
    protected void onTick() {
        updateConnectionState();
    }

    @Override
    public void onResume() {
        super.onResume();
        refreshValues();
        updateConnectionState();
    }

    private void bindToggles() {
        swAutoConnect.setChecked(settings.isAutoConnect());
        swBackgroundConnect.setChecked(settings.isBackgroundConnect());
        swOverspeed.setChecked(settings.alertOverspeed());
        swCoolant.setChecked(settings.alertCoolant());
        swLowFuel.setChecked(settings.alertLowFuel());
        swService.setChecked(settings.alertService());
        swCold.setChecked(settings.alertColdEngine());

        swAutoConnect.setOnCheckedChangeListener((v, checked) -> settings.setAutoConnect(checked));
        swBackgroundConnect.setOnCheckedChangeListener((v, checked) -> {
            settings.setBackgroundConnect(checked);
            Intent intent = new Intent(requireContext(), XsrBleService.class);
            if (checked) {
                intent.setAction(XsrBleService.ACTION_BACKGROUND_CONNECT);
                try {
                    ContextCompat.startForegroundService(requireContext(), intent);
                } catch (Exception e) {
                    Toast.makeText(requireContext(),
                            "Could not start background connection", Toast.LENGTH_SHORT).show();
                }
                Toast.makeText(requireContext(),
                        "Background connection on — Android will show an ongoing notification",
                        Toast.LENGTH_LONG).show();
            } else {
                intent.setAction(XsrBleService.ACTION_DISABLE_BACKGROUND);
                try {
                    requireContext().startService(intent);
                } catch (Exception ignored) {
                }
            }
        });
        swOverspeed.setOnCheckedChangeListener((v, checked) -> settings.setAlertOverspeed(checked));
        swCoolant.setOnCheckedChangeListener((v, checked) -> settings.setAlertCoolant(checked));
        swLowFuel.setOnCheckedChangeListener((v, checked) -> settings.setAlertLowFuel(checked));
        swService.setOnCheckedChangeListener((v, checked) -> settings.setAlertService(checked));
        swCold.setOnCheckedChangeListener((v, checked) -> settings.setAlertColdEngine(checked));
    }

    private void bindConnection(View view) {
        btnToggleConnection.setOnClickListener(v -> {
            if (host == null) return;
            if (XsrBleService.sIsConnected || XsrBleService.sSessionActive) host.disconnect();
            else host.connect();
            v.postDelayed(this::updateConnectionState, 300L);
        });

        view.findViewById(R.id.btnEditPasskey).setOnClickListener(v -> editPasskey());
        view.findViewById(R.id.btnChangeBike).setOnClickListener(v -> {
            Intent intent = new Intent(requireContext(), SetupActivity.class);
            intent.putExtra(SetupActivity.EXTRA_EDIT, true);
            startActivity(intent);
        });
    }

    private void bindRiding(View view) {
        swRecordRoute.setChecked(settings.isRecordRoute());
        swRecordRoute.setOnCheckedChangeListener((v, checked) -> {
            settings.setRecordRoute(checked);
            try {
                requireContext().startService(new Intent(requireContext(), XsrBleService.class)
                        .setAction(XsrBleService.ACTION_REFRESH_GPS));
            } catch (Exception ignored) {
            }
        });
        gpsModeGroup.check(settings.isGpsBatterySaver() ? R.id.btnGpsSaver : R.id.btnGpsDetailed);
        gpsModeGroup.addOnButtonCheckedListener((group, checkedId, isChecked) -> {
            if (!isChecked) return;
            boolean saver = checkedId == R.id.btnGpsSaver;
            if (saver == settings.isGpsBatterySaver()) return;
            settings.setGpsBatterySaver(saver);
            try {
                requireContext().startService(new Intent(requireContext(), XsrBleService.class)
                        .setAction(XsrBleService.ACTION_REFRESH_GPS));
            } catch (Exception ignored) {
            }
        });

        view.findViewById(R.id.btnBackgroundLocation).setOnClickListener(v -> {
            try {
                startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.fromParts("package", requireContext().getPackageName(), null)));
            } catch (Exception ignored) {
            }
        });
    }

    private void bindUnits(View view) {
        MaterialButtonToggleGroup group = view.findViewById(R.id.unitsGroup);
        group.check(settings.isImperial() ? R.id.btnImperial : R.id.btnMetric);
        group.addOnButtonCheckedListener((g, checkedId, isChecked) -> {
            if (!isChecked) return;
            boolean imperial = checkedId == R.id.btnImperial;
            if (imperial == settings.isImperial()) return;
            settings.setImperial(imperial);
            refreshValues();
        });
    }

    private void bindFuel() {
        btnTankCapacity.setOnClickListener(v -> promptDecimal("Tank capacity",
                settings.isImperial() ? "Tank capacity in US gallons" : "Tank capacity in litres",
                settings.isImperial()
                        ? settings.getTankCapacityL() * Units.L_TO_US_GAL
                        : settings.getTankCapacityL(),
                value -> {
                    float litres = settings.isImperial()
                            ? (float) (value / Units.L_TO_US_GAL) : (float) value;
                    settings.setTankCapacityL(litres);
                    fuelManager.setRemainingLitres(fuelManager.getRemainingLitres());
                    XsrBleService.sFuelRemainingL = fuelManager.getRemainingLitres();
                    XsrBleService.sEstimatedRangeKm = fuelManager.getEstimatedRangeKm(
                            fuelManager.getBestMileageKmL(XsrBleService.sTripAvgMileage));
                    refreshValues();
                }));

        btnReserve.setOnClickListener(v -> promptDecimal("Reserve warning",
                settings.isImperial() ? "Reserve in US gallons" : "Reserve in litres",
                settings.isImperial()
                        ? settings.getReserveL() * Units.L_TO_US_GAL
                        : settings.getReserveL(),
                value -> {
                    float litres = settings.isImperial()
                            ? (float) (value / Units.L_TO_US_GAL) : (float) value;
                    settings.setReserveL(litres);
                    refreshValues();
                }));
    }

    private void bindAlerts() {
        btnOverspeedLimit.setOnClickListener(v -> promptInteger("Overspeed limit",
                settings.isImperial() ? "mph" : "km/h",
                settings.isImperial()
                        ? (int) Math.round(settings.overspeedKmh() * Units.KMH_TO_MPH)
                        : settings.overspeedKmh(),
                value -> {
                    int kmh = settings.isImperial()
                            ? (int) Math.round(value / Units.KMH_TO_MPH) : value;
                    settings.setOverspeedKmh(kmh);
                    refreshValues();
                }));

        btnCoolantLimit.setOnClickListener(v -> promptInteger("Coolant limit",
                settings.isImperial() ? "°F" : "°C",
                settings.isImperial()
                        ? (int) Math.round(settings.coolantLimitC() * 9.0 / 5.0 + 32.0)
                        : settings.coolantLimitC(),
                value -> {
                    int celsius = settings.isImperial()
                            ? (int) Math.round((value - 32) * 5.0 / 9.0) : value;
                    settings.setCoolantLimitC(celsius);
                    refreshValues();
                }));
    }

    private void bindDataActions(View view) {
        view.findViewById(R.id.btnExportData).setOnClickListener(v -> exportEverything());

        // Debug builds only: seed demo rides for UI testing. The button is
        // gone in release builds and the seeder is never referenced there.
        View seedDemo = view.findViewById(R.id.btnSeedDemo);
        if (com.xsr.companion.BuildConfig.DEBUG) {
            seedDemo.setVisibility(View.VISIBLE);
            seedDemo.setOnClickListener(v -> {
                Toast.makeText(requireContext(), "Seeding demo rides…",
                        Toast.LENGTH_SHORT).show();
                io.execute(() -> {
                    int count = com.xsr.companion.util.DebugSeedData
                            .seedDemoRides(requireContext(), 8);
                    if (!isAdded()) return;
                    requireActivity().runOnUiThread(() -> Toast.makeText(
                            requireContext(),
                            getString(R.string.seeded_demo_n, count),
                            Toast.LENGTH_LONG).show());
                });
            });
        }

        view.findViewById(R.id.btnClearRides).setOnClickListener(v ->
                new MaterialAlertDialogBuilder(requireContext())
                        .setTitle("Delete all rides?")
                        .setMessage("Every ride, GPS point and GPX file on this phone is removed. "
                                + "Fuel and service history are kept.")
                        .setNegativeButton(R.string.action_cancel, null)
                        .setPositiveButton(R.string.action_delete, (d, w) -> {
                            io.execute(() -> {
                                db.clearAllRideData();
                                if (!isAdded()) return;
                                requireActivity().runOnUiThread(() ->
                                        Toast.makeText(requireContext(), "Ride history cleared",
                                                Toast.LENGTH_SHORT).show());
                            });
                        })
                        .show());

        view.findViewById(R.id.btnClearDtc).setOnClickListener(v ->
                new MaterialAlertDialogBuilder(requireContext())
                        .setTitle("Clear DTC history?")
                        .setMessage("Only the history stored on this phone is removed. "
                                + "Active ECU codes are not cleared.")
                        .setNegativeButton(R.string.action_cancel, null)
                        .setPositiveButton("Clear", (d, w) -> {
                            db.clearDtcLog();
                            Toast.makeText(requireContext(), "DTC history cleared",
                                    Toast.LENGTH_SHORT).show();
                        })
                        .show());

        String version = "Version 2.0";
        try {
            version = "Version " + requireContext().getPackageManager()
                    .getPackageInfo(requireContext().getPackageName(), 0).versionName;
        } catch (Exception ignored) {
        }
        ((TextView) view.findViewById(R.id.tvVersion)).setText(version);
    }

    private void refreshValues() {
        if (!isAdded()) return;

        btnTankCapacity.setText(settings.isImperial()
                ? String.format(Locale.getDefault(), "%.1f gal",
                settings.getTankCapacityL() * Units.L_TO_US_GAL)
                : String.format(Locale.getDefault(), "%.1f L", settings.getTankCapacityL()));

        btnReserve.setText(settings.isImperial()
                ? String.format(Locale.getDefault(), "%.1f gal",
                settings.getReserveL() * Units.L_TO_US_GAL)
                : String.format(Locale.getDefault(), "%.1f L", settings.getReserveL()));

        btnOverspeedLimit.setText(settings.isImperial()
                ? String.format(Locale.getDefault(), "%d mph",
                Math.round(settings.overspeedKmh() * Units.KMH_TO_MPH))
                : String.format(Locale.getDefault(), "%d km/h", settings.overspeedKmh()));

        btnCoolantLimit.setText(settings.isImperial()
                ? String.format(Locale.getDefault(), "%d °F",
                Math.round(settings.coolantLimitC() * 9.0 / 5.0 + 32.0))
                : String.format(Locale.getDefault(), "%d °C", settings.coolantLimitC()));

        boolean backgroundLocation = ContextCompat.checkSelfPermission(requireContext(),
                Manifest.permission.ACCESS_BACKGROUND_LOCATION) == PackageManager.PERMISSION_GRANTED;
        tvBackgroundLocation.setText(backgroundLocation
                ? "Allowed — background rides record GPS"
                : "Allow all the time to record GPS on background rides");

        updateConnectionState();
        updateCloudBackupUi();
    }

    private void bindCloudBackup(View view) {
        groupCloudSignedOut = view.findViewById(R.id.groupCloudSignedOut);
        groupCloudSignedIn = view.findViewById(R.id.groupCloudSignedIn);
        tvCloudEmail = view.findViewById(R.id.tvCloudEmail);
        tvCloudLastSync = view.findViewById(R.id.tvCloudLastSync);
        tvCloudSyncError = view.findViewById(R.id.tvCloudSyncError);
        btnCloudSignIn = view.findViewById(R.id.btnCloudSignIn);
        btnCloudSyncNow = view.findViewById(R.id.btnCloudSyncNow);
        btnCloudRestore = view.findViewById(R.id.btnCloudRestore);
        btnCloudSignOut = view.findViewById(R.id.btnCloudSignOut);

        btnCloudSignIn.setOnClickListener(v -> {
            CloudSyncDialogFragment dialog = CloudSyncDialogFragment.newInstance();
            dialog.setOnSyncCompletedListener(this::updateCloudBackupUi);
            dialog.show(getParentFragmentManager(), "cloud_sync");
        });

        btnCloudSyncNow.setOnClickListener(v -> {
            btnCloudSyncNow.setEnabled(false);
            btnCloudSyncNow.setText("Syncing...");
            sync.syncNow(result -> {
                if (!isAdded()) return;
                btnCloudSyncNow.setEnabled(true);
                btnCloudSyncNow.setText("Sync now");
                updateCloudBackupUi();
                if (result.success) {
                    Toast.makeText(requireContext(), "Sync completed", Toast.LENGTH_SHORT).show();
                } else {
                    Toast.makeText(requireContext(), "Sync failed: " + result.errorMessage, Toast.LENGTH_LONG).show();
                }
            });
        });

        btnCloudRestore.setOnClickListener(v -> {
            new MaterialAlertDialogBuilder(requireContext())
                    .setTitle("Restore from cloud?")
                    .setMessage("This will pull your rides, fuel, and service records from the cloud and merge them with this device.")
                    .setNegativeButton(R.string.action_cancel, null)
                    .setPositiveButton("Restore", (d, w) -> {
                        btnCloudRestore.setEnabled(false);
                        btnCloudRestore.setText("Restoring...");
                        sync.firstSync(result -> {
                            if (!isAdded()) return;
                            btnCloudRestore.setEnabled(true);
                            btnCloudRestore.setText("Restore");
                            updateCloudBackupUi();
                            if (result.success) {
                                Toast.makeText(requireContext(), result.getSummaryMessage(), Toast.LENGTH_LONG).show();
                            } else {
                                Toast.makeText(requireContext(), "Restore failed: " + result.errorMessage, Toast.LENGTH_LONG).show();
                            }
                        });
                    })
                    .show();
        });

        btnCloudSignOut.setOnClickListener(v -> {
            new MaterialAlertDialogBuilder(requireContext())
                    .setTitle("Sign out?")
                    .setMessage("Your local data will remain intact on this phone. Automatic cloud backup will pause until you sign in again.")
                    .setNegativeButton(R.string.action_cancel, null)
                    .setPositiveButton("Sign out", (d, w) -> {
                        auth.signOut(new AuthManager.AuthCallback() {
                            @Override
                            public void onSuccess(String message) {
                                if (!isAdded()) return;
                                SyncScheduler.cancel(requireContext());
                                updateCloudBackupUi();
                                Toast.makeText(requireContext(), "Signed out", Toast.LENGTH_SHORT).show();
                            }

                            @Override
                            public void onError(String error) {
                                if (!isAdded()) return;
                                updateCloudBackupUi();
                            }
                        });
                    })
                    .show();
        });

        updateCloudBackupUi();
    }

    private void updateCloudBackupUi() {
        if (!isAdded() || getView() == null) return;
        boolean signedIn = auth.isSignedIn();
        groupCloudSignedOut.setVisibility(signedIn ? View.GONE : View.VISIBLE);
        groupCloudSignedIn.setVisibility(signedIn ? View.VISIBLE : View.GONE);

        if (signedIn) {
            tvCloudEmail.setText(auth.getEmail() != null ? auth.getEmail() : "Signed in");

            long lastSync = auth.getLastSyncAt();
            if (lastSync > 0) {
                long diffMs = System.currentTimeMillis() - lastSync;
                String relative;
                if (diffMs < 60_000) {
                    relative = "Just now";
                } else if (diffMs < 3600_000) {
                    relative = (diffMs / 60_000) + " minutes ago";
                } else if (diffMs < 86400_000) {
                    relative = (diffMs / 3600_000) + " hours ago";
                } else {
                    SimpleDateFormat sdf = new SimpleDateFormat("MMM dd, HH:mm", Locale.getDefault());
                    relative = sdf.format(new Date(lastSync));
                }
                tvCloudLastSync.setText("Last synced: " + relative);
            } else {
                tvCloudLastSync.setText("Last synced: Never");
            }

            String error = auth.getLastSyncError();
            if ("FAILED".equals(auth.getLastSyncStatus()) && error != null && !error.isEmpty()) {
                tvCloudSyncError.setVisibility(View.VISIBLE);
                tvCloudSyncError.setText("Last sync failed: " + error);
            } else {
                tvCloudSyncError.setVisibility(View.GONE);
            }
        }
    }

    private void updateConnectionState() {
        if (!isAdded() || getView() == null) return;
        boolean linked = XsrBleService.sIsConnected || XsrBleService.sSessionActive;
        btnToggleConnection.setText(linked
                ? R.string.action_disconnect : R.string.action_connect);

        String passkey = servicePrefs.getString(XsrBleService.PREF_PASSKEY, "");
        tvPasskey.setText(passkey == null || passkey.trim().isEmpty()
                ? "Not set — enter a passkey if pairing needs one"
                : "••••••••");

        if (tvBikeName != null && settings != null) {
            String custom = settings.getBikeName();
            tvBikeName.setText(custom.isEmpty()
                    ? BikeProfile.findByIdOrFallback(settings.getBikeId()).name
                    : custom);
        }
    }

    private void editPasskey() {
        EditText input = new EditText(requireContext());
        input.setInputType(InputType.TYPE_CLASS_TEXT);
        input.setHint("Passkey or 24-character QR payload");
        String current = servicePrefs.getString(XsrBleService.PREF_PASSKEY, "");
        input.setText(current);
        input.setSelectAllOnFocus(true);
        int pad = (int) (20 * getResources().getDisplayMetrics().density);
        input.setPadding(pad, pad / 2, pad, pad / 2);

        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("CCU passkey")
                .setMessage("Enter your 6-character CCU passkey or paste the 24-character "
                        + "CCU QR payload (not a QR image). For compatibility, a VIN can "
                        + "also be entered; its last 6 characters will be tried as a passkey, "
                        + "but this is not verified. Leave empty to try the last 6 characters "
                        + "of the CCU ID automatically.")
                .setView(input)
                .setNegativeButton(R.string.action_cancel, null)
                .setPositiveButton(R.string.action_save, (d, w) -> {
                    servicePrefs.edit()
                            .putString(XsrBleService.PREF_PASSKEY,
                                    input.getText().toString().trim())
                            .apply();
                    XsrBleService service = service();
                    if (service != null) service.retryAuthentication();
                    updateConnectionState();
                })
                .show();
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

    private interface DecimalCallback {
        void onValue(double value);
    }

    private interface IntegerCallback {
        void onValue(int value);
    }

    private void promptDecimal(String title, String hint, double current,
                               DecimalCallback callback) {
        EditText input = new EditText(requireContext());
        input.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        input.setHint(hint);
        input.setText(String.format(Locale.US, "%.2f", current));
        input.setSelectAllOnFocus(true);
        int pad = (int) (20 * getResources().getDisplayMetrics().density);
        input.setPadding(pad, pad / 2, pad, pad / 2);

        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(title)
                .setView(input)
                .setNegativeButton(R.string.action_cancel, null)
                .setPositiveButton(R.string.action_save, (d, w) -> {
                    double value;
                    try {
                        value = Double.parseDouble(input.getText().toString().trim());
                    } catch (Exception e) {
                        return;
                    }
                    if (value <= 0) return;
                    callback.onValue(value);
                })
                .show();
    }

    private void promptInteger(String title, String unit, int current,
                               IntegerCallback callback) {
        EditText input = new EditText(requireContext());
        input.setInputType(InputType.TYPE_CLASS_NUMBER);
        input.setHint(unit);
        input.setText(String.valueOf(current));
        input.setSelectAllOnFocus(true);
        int pad = (int) (20 * getResources().getDisplayMetrics().density);
        input.setPadding(pad, pad / 2, pad, pad / 2);

        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(title + " (" + unit + ")")
                .setView(input)
                .setNegativeButton(R.string.action_cancel, null)
                .setPositiveButton(R.string.action_save, (d, w) -> {
                    int value;
                    try {
                        value = Integer.parseInt(input.getText().toString().trim());
                    } catch (Exception e) {
                        return;
                    }
                    if (value <= 0) return;
                    callback.onValue(value);
                })
                .show();
    }

    @Override
    public void onDestroy() {
        io.shutdownNow();
        super.onDestroy();
    }
}
