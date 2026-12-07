package com.xsr.companion.ui;

import android.content.Intent;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.widget.ArrayAdapter;
import android.widget.AutoCompleteTextView;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;

import com.xsr.companion.R;
import com.xsr.companion.bike.BikePhoto;
import com.xsr.companion.bike.BikeProfile;
import com.xsr.companion.settings.SettingsManager;

/**
 * First-run setup (and later "change bike" editor from Settings).
 * The rider types their bike — known Y-Connect models are offered as
 * suggestions, but anything can be entered since support is protocol-based,
 * not list-based. Also confirms tank size and optionally stores a personal
 * bike photo. Everything stays on the phone.
 */
public class SetupActivity extends AppCompatActivity {

    /** Open in edit mode (from Settings) instead of first-run mode. */
    public static final String EXTRA_EDIT = "extra_edit";

    private SettingsManager settings;
    private boolean editMode;
    private AutoCompleteTextView actBike;
    private TextView tvBikeMatch;
    private EditText etTank;
    private ImageView imgPreview;

    private Uri pendingPhoto;
    private boolean removePhoto;

    private final ActivityResultLauncher<String> pickPhoto =
            registerForActivityResult(new ActivityResultContracts.GetContent(), uri -> {
                if (uri != null) {
                    pendingPhoto = uri;
                    removePhoto = false;
                    previewUri(uri);
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        settings = SettingsManager.get(this);
        editMode = getIntent().getBooleanExtra(EXTRA_EDIT, false);
        setContentView(R.layout.activity_setup);

        actBike = findViewById(R.id.actBike);
        tvBikeMatch = findViewById(R.id.tvBikeMatch);
        etTank = findViewById(R.id.etTank);
        imgPreview = findViewById(R.id.imgBikePreview);

        ArrayAdapter<String> suggestions = new ArrayAdapter<>(
                this, android.R.layout.simple_dropdown_item_1line,
                BikeProfile.suggestionNames());
        actBike.setAdapter(suggestions);

        String currentName = settings.getBikeName();
        if (currentName.isEmpty()) {
            currentName = BikeProfile.findByIdOrFallback(settings.getBikeId()).name;
        }
        actBike.setText(currentName);
        actBike.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int st, int c, int a) {}
            @Override public void onTextChanged(CharSequence s, int st, int b, int c) {}
            @Override public void afterTextChanged(Editable s) {
                updateMatchNote(s.toString());
            }
        });
        updateMatchNote(currentName);

        float tank = editMode ? settings.getTankCapacityL() : BikeProfile.DEFAULT_TANK_L;
        etTank.setText(trimFloat(tank));
        previewStoredPhoto();

        findViewById(R.id.btnPickPhoto).setOnClickListener(v -> pickPhoto.launch("image/*"));
        findViewById(R.id.btnRemovePhoto).setOnClickListener(v -> {
            pendingPhoto = null;
            removePhoto = true;
            imgPreview.setImageResource(R.drawable.img_bike_silhouette);
        });
        findViewById(R.id.btnContinue).setOnClickListener(v -> saveAndFinish());
    }

    private void updateMatchNote(String input) {
        String id = BikeProfile.matchIdOrFallback(input);
        BikeProfile profile = BikeProfile.findByIdOrFallback(id);
        if (BikeProfile.FALLBACK_ID.equals(id)) {
            tvBikeMatch.setText(getString(R.string.setup_best_effort));
        } else {
            tvBikeMatch.setText(getString(R.string.setup_verified)
                    + " · " + profile.heroName);
        }
    }

    private void previewStoredPhoto() {
        Bitmap bmp = BikePhoto.decodeSampled(
                settings.getBikePhotoPath(), BikePhoto.HERO_LONG_EDGE_PX);
        if (bmp != null) imgPreview.setImageBitmap(bmp);
    }

    private void previewUri(Uri uri) {
        try {
            imgPreview.setImageURI(uri);
        } catch (Exception e) {
            imgPreview.setImageResource(R.drawable.img_bike_silhouette);
        }
    }

    private void saveAndFinish() {
        String name = actBike.getText() != null
                ? actBike.getText().toString().trim() : "";
        if (name.isEmpty()) {
            Toast.makeText(this, R.string.setup_bike_required, Toast.LENGTH_SHORT).show();
            return;
        }
        settings.setBikeId(BikeProfile.matchIdOrFallback(name));
        settings.setBikeName(name);

        float tank = BikeProfile.DEFAULT_TANK_L;
        try {
            tank = Float.parseFloat(etTank.getText().toString().trim());
        } catch (NumberFormatException ignored) {}
        settings.setTankCapacityL(BikeProfile.clampTankLitres(tank));

        if (removePhoto) {
            BikePhoto.clear(this);
            settings.setBikePhotoPath("");
        } else if (pendingPhoto != null) {
            String path = BikePhoto.importPhoto(this, pendingPhoto);
            if (path != null) {
                settings.setBikePhotoPath(path);
            } else {
                Toast.makeText(this, R.string.setup_photo_failed, Toast.LENGTH_SHORT).show();
            }
        }

        settings.setFirstRunDone();

        if (!editMode) {
            Intent intent = new Intent(this, MainActivity.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            startActivity(intent);
        }
        finish();
    }

    private static String trimFloat(float value) {
        if (value == Math.round(value)) return String.valueOf(Math.round(value));
        return String.valueOf(value);
    }
}
