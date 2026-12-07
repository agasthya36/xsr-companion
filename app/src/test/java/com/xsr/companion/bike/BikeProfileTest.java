package com.xsr.companion.bike;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.HashSet;
import java.util.Set;

import org.junit.Test;

public class BikeProfileTest {

    @Test
    public void catalog_hasUniqueIdsAndNames() {
        assertTrue("catalog must not be empty", BikeProfile.CATALOG.size() >= 2);
        Set<String> ids = new HashSet<>();
        for (BikeProfile profile : BikeProfile.CATALOG) {
            assertNotNull(profile.id);
            assertNotNull(profile.name);
            assertNotNull(profile.heroName);
            assertTrue("blank id", !profile.id.trim().isEmpty());
            assertTrue("blank name", !profile.name.trim().isEmpty());
            assertTrue("blank heroName", !profile.heroName.trim().isEmpty());
            assertTrue("duplicate id: " + profile.id, ids.add(profile.id));
        }
    }

    @Test
    public void catalog_hasGenericFallback() {
        BikeProfile fallback = BikeProfile.findById(BikeProfile.FALLBACK_ID);
        assertNotNull("generic fallback entry is required", fallback);
    }

    @Test
    public void catalog_hasAtLeastOneVerifiedFamily() {
        boolean anyVerified = false;
        for (BikeProfile profile : BikeProfile.CATALOG) {
            anyVerified |= profile.verifiedBle;
        }
        assertTrue("at least one BLE-verified family is required", anyVerified);
    }

    @Test
    public void findById_resolvesKnownBike() {
        BikeProfile xsr = BikeProfile.findById("xsr155");
        assertNotNull(xsr);
        assertEquals("XSR 155", xsr.heroName);
    }

    @Test
    public void findById_returnsNullForUnknownAndNull() {
        assertNull(BikeProfile.findById("does-not-exist"));
        assertNull(BikeProfile.findById(null));
        assertNull(BikeProfile.findById("  "));
    }

    @Test
    public void matchIdOrFallback_matchesCatalogNames() {
        assertEquals("xsr155", BikeProfile.matchIdOrFallback("Yamaha XSR 155"));
        assertEquals("xsr155", BikeProfile.matchIdOrFallback("  xsr 155  "));
        assertEquals("mt15", BikeProfile.matchIdOrFallback("MT-15"));
        assertEquals("r15", BikeProfile.matchIdOrFallback("yzf-r15"));
    }

    @Test
    public void matchIdOrFallback_fallsBackForAnythingElse() {
        assertEquals(BikeProfile.FALLBACK_ID, BikeProfile.matchIdOrFallback("Yamaha FZ-X"));
        assertEquals(BikeProfile.FALLBACK_ID, BikeProfile.matchIdOrFallback("My Street Triple"));
        assertEquals(BikeProfile.FALLBACK_ID, BikeProfile.matchIdOrFallback(""));
        assertEquals(BikeProfile.FALLBACK_ID, BikeProfile.matchIdOrFallback(null));
    }

    @Test
    public void suggestionNames_matchesCatalog() {
        assertEquals(BikeProfile.CATALOG.size(), BikeProfile.suggestionNames().length);
    }

    @Test
    public void findByIdOrFallback_neverReturnsNull() {
        assertNotNull(BikeProfile.findByIdOrFallback("xsr155"));
        assertNotNull(BikeProfile.findByIdOrFallback("does-not-exist"));
        assertNotNull(BikeProfile.findByIdOrFallback(null));
        assertEquals(BikeProfile.FALLBACK_ID,
                BikeProfile.findByIdOrFallback("does-not-exist").id);
    }

    @Test
    public void clampTankLitres_acceptsSaneValues() {
        assertEquals(10.0f, BikeProfile.clampTankLitres(10.0f), 0.0f);
        assertEquals(BikeProfile.DEFAULT_TANK_L,
                BikeProfile.clampTankLitres(BikeProfile.DEFAULT_TANK_L), 0.0f);
    }

    @Test
    public void clampTankLitres_rejectsGarbage() {
        assertEquals(BikeProfile.MIN_TANK_L, BikeProfile.clampTankLitres(0f), 0.0f);
        assertEquals(BikeProfile.MIN_TANK_L, BikeProfile.clampTankLitres(-5f), 0.0f);
        assertEquals(BikeProfile.MIN_TANK_L, BikeProfile.clampTankLitres(Float.NaN), 0.0f);
        assertEquals(BikeProfile.MAX_TANK_L, BikeProfile.clampTankLitres(500f), 0.0f);
    }
}
