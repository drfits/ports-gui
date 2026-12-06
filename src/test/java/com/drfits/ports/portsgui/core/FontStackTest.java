package com.drfits.ports.portsgui.core;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Pure chain resolution: the two shipped faces, then the platform defaults. */
class FontStackTest {

    private static FontStack.Families resolveWith(String... registered) {
        Set<String> names = Set.copyOf(List.of(registered));
        return FontStack.resolve(names::contains);
    }

    @Test
    void shippedFacesWinWhenRegistered() {
        FontStack.Families families = resolveWith("Inter", "JetBrains Mono");

        assertEquals("Inter", families.ui());
        assertEquals("JetBrains Mono", families.mono());
    }

    @Test
    void anyOtherInstalledFamilyIsIgnored() {
        FontStack.Families families = resolveWith("SF Pro Text", "Helvetica Neue", "Menlo",
                "DejaVu Sans", "DejaVu Sans Mono");

        assertEquals(FontStack.UI_FALLBACK, families.ui());
        assertEquals(FontStack.MONO_FALLBACK, families.mono());
    }

    @Test
    void eachFaceFallsBackOnItsOwn() {
        FontStack.Families families = resolveWith("JetBrains Mono");

        assertEquals("System", families.ui());
        assertEquals("JetBrains Mono", families.mono());
    }

    @Test
    void emptyRegistrationStillYieldsASansAndAMonoPair() {
        FontStack.Families families = FontStack.resolve(name -> false);

        assertEquals(FontStack.UI_FALLBACK, families.ui());
        assertEquals(FontStack.MONO_FALLBACK, families.mono());
    }

    @Test
    void blankNamesDegradeToTheFallbacks() {
        FontStack.Families families = new FontStack.Families("  ", null);

        assertEquals(FontStack.UI_FALLBACK, families.ui());
        assertEquals(FontStack.MONO_FALLBACK, families.mono());
    }

    @Test
    void aMissingProbeIsRejected() {
        assertThrows(NullPointerException.class, () -> FontStack.resolve(null));
    }
}
