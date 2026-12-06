package com.drfits.ports.portsgui.ui.nav;

import com.drfits.ports.portsgui.ui.badges.Badge;
import com.drfits.ports.portsgui.ui.badges.ShortcutChip;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NavDestinationTest {

    @Test
    void exposesTheFourPrototypeDestinationsInOrder() {
        assertArrayEquals(new NavDestination[]{
                NavDestination.INSTALLED, NavDestination.SEARCH,
                NavDestination.GUARD, NavDestination.SETTINGS
        }, NavDestination.values());
    }

    @Test
    void idsAndLocalizationKeysAreUniqueAndNonBlank() {
        Set<String> ids = new HashSet<>();
        Set<String> titles = new HashSet<>();
        Set<String> accessibles = new HashSet<>();
        for (NavDestination destination : NavDestination.values()) {
            assertTrue(ids.add(destination.id()), destination.id());
            assertFalse(destination.id().isBlank());
            assertTrue(titles.add(destination.titleKey()), destination.titleKey());
            assertTrue(destination.titleKey().startsWith("nav."));
            assertTrue(accessibles.add(destination.accessibleKey()), destination.accessibleKey());
            assertTrue(destination.accessibleKey().startsWith("shell."));
        }
    }

    @Test
    void chipsMatchTheRealAcceleratorsAndInstalledShowsThePillInstead() {
        assertNull(NavDestination.INSTALLED.chip());
        assertEquals(ShortcutChip.CMD_2, NavDestination.SEARCH.chip());
        assertEquals(ShortcutChip.CMD_3, NavDestination.GUARD.chip());
        assertEquals(ShortcutChip.CMD_COMMA, NavDestination.SETTINGS.chip());
    }

    @Test
    void onlyInstalledAndGuardCarryCountersWithThePrototypeTones() {
        assertNull(NavDestination.INSTALLED.countTone());
        assertEquals(Badge.Tone.WARNING, NavDestination.GUARD.countTone());
        assertNull(NavDestination.SEARCH.countTone());
        assertNull(NavDestination.SETTINGS.countTone());
        for (NavDestination destination : NavDestination.values()) {
            assertNotNull(destination.icon(), destination.name());
        }
    }
}
