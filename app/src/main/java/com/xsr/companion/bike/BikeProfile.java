package com.xsr.companion.bike;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * One Yamaha Y-Connect bike the app can pair with, plus the static catalog
 * offered in first-run setup.
 *
 * <p>Plain text model names are descriptive compatibility statements, not
 * branding: no Yamaha imagery, logos, or trademarks are bundled. Tank
 * capacities are intentionally NOT baked in per model (factory figures vary
 * by market and year); setup asks the rider to confirm their tank size with
 * {@link #DEFAULT_TANK_L} as the starting point.
 *
 * <p>Android-free on purpose so it stays unit-testable on the JVM.
 */
public final class BikeProfile {

    /** Default tank size (litres) prefilled in setup when nothing is known. */
    public static final float DEFAULT_TANK_L = 10.0f;

    /** Smallest / largest tank size setup will accept (litres). */
    public static final float MIN_TANK_L = 1.0f;
    public static final float MAX_TANK_L = 60.0f;

    /** Id of the generic catch-all entry, also used when nothing is stored. */
    public static final String FALLBACK_ID = "other";

    public final String id;
    /** Full descriptive name, e.g. "Yamaha XSR 155". */
    public final String name;
    /** Short name shown on the dashboard hero, e.g. "XSR 155". */
    public final String heroName;
    /** True when the BLE mapping is verified on this family (SCCU1). */
    public final boolean verifiedBle;

    public BikeProfile(String id, String name, String heroName, boolean verifiedBle) {
        this.id = id;
        this.name = name;
        this.heroName = heroName;
        this.verifiedBle = verifiedBle;
    }

    public static final List<BikeProfile> CATALOG;

    static {
        List<BikeProfile> list = new ArrayList<>();
        list.add(new BikeProfile("xsr155", "Yamaha XSR 155", "XSR 155", true));
        list.add(new BikeProfile("mt15", "Yamaha MT-15", "MT-15", true));
        list.add(new BikeProfile("r15", "Yamaha YZF-R15", "YZF-R15", true));
        list.add(new BikeProfile("aerox", "Yamaha Aerox 155", "Aerox 155", true));
        list.add(new BikeProfile("nmax", "Yamaha NMAX 155", "NMAX 155", true));
        list.add(new BikeProfile(FALLBACK_ID, "Other Yamaha Y-Connect", "My Bike", false));
        CATALOG = Collections.unmodifiableList(list);
    }

    /** Returns the profile for {@code id}, or null when unknown. */
    public static BikeProfile findById(String id) {
        if (id == null) return null;
        for (BikeProfile profile : CATALOG) {
            if (profile.id.equals(id)) return profile;
        }
        return null;
    }

    /** Returns the profile for {@code id}, or the generic entry as fallback. */
    public static BikeProfile findByIdOrFallback(String id) {
        BikeProfile found = findById(id);
        return found != null ? found : findById(FALLBACK_ID);
    }

    /**
     * Matches free-typed setup input against the catalog (case-insensitive,
     * trimmed). Returns the matched profile id, or {@link #FALLBACK_ID} when
     * the rider typed something not in the catalog — any Y-Connect bike can
     * still connect, it just shows their own label.
     */
    public static String matchIdOrFallback(String input) {
        if (input != null) {
            String clean = input.trim();
            for (BikeProfile profile : CATALOG) {
                if (profile.name.equalsIgnoreCase(clean)
                        || profile.heroName.equalsIgnoreCase(clean)) {
                    return profile.id;
                }
            }
        }
        return FALLBACK_ID;
    }

    /** Display names offered as type-ahead suggestions in setup. */
    public static String[] suggestionNames() {
        String[] names = new String[CATALOG.size()];
        for (int i = 0; i < CATALOG.size(); i++) {
            names[i] = CATALOG.get(i).name;
        }
        return names;
    }

    /** Clamps a user-entered tank size into the acceptable range. */
    public static float clampTankLitres(float litres) {
        if (!(litres > 0f)) return MIN_TANK_L;
        if (litres < MIN_TANK_L) return MIN_TANK_L;
        if (litres > MAX_TANK_L) return MAX_TANK_L;
        return litres;
    }
}
