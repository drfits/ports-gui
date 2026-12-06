package com.drfits.ports.portsgui.ui.ports;

import com.drfits.ports.portsgui.core.Messages;
import com.drfits.ports.portsgui.core.PortEntry;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PortRowTest {

    @Test
    void activeOutdatedPortIsOrangeWithUpdateTooltip() {
        PortRow row = new PortRow(new PortEntry("zlib", "1.3.1_0", true), "1.3.2_0");

        assertEquals("#FF9F0A", row.dotColor());
        assertEquals("Update available: 1.3.1_0 -> 1.3.2_0", row.dotTooltip());
        assertEquals("1.3.1_0 → 1.3.2_0", row.versionLabel());
        assertTrue(row.outdated());
    }

    @Test
    void activeCurrentPortIsGreen() {
        PortRow row = new PortRow(new PortEntry("aom", "3.15.3_0", true), null);

        assertEquals("#28CD41", row.dotColor());
        assertEquals("Active and up to date.", row.dotTooltip());
        assertEquals("3.15.3_0", row.versionLabel());
        assertFalse(row.outdated());
    }

    @Test
    void inactivePortIsGrayEvenWhenOutdated() {
        PortRow row = new PortRow(new PortEntry("aom", "3.15.1_0", false), "3.15.4_0");

        assertEquals("#8E8E93", row.dotColor());
        assertEquals("Inactive build kept for rollback.", row.dotTooltip());
    }

    @Test
    void variantsComeFromTheInstalledVersion() {
        PortRow row = new PortRow(new PortEntry("python314", "3.14.0_1+universal", true), null);

        assertEquals("+universal", row.variantsLabel());
        assertEquals("python314", row.name());
        assertEquals("python314@3.14.0_1", row.key());
    }

    @Test
    void installedAtIsOptionalAndPreserved() {
        PortEntry entry = new PortEntry("zlib", "1.3.1_0", true);
        Instant at = Instant.parse("2024-05-06T12:30:00Z");

        assertNull(new PortRow(entry, null).installedAt());
        assertEquals(at, new PortRow(entry, null, at).installedAt());
    }

    @Test
    void statusLabelDescribesUpdateAndActivation() {
        assertEquals("Outdated",
                new PortRow(new PortEntry("zlib", "1.3.1_0", true), "1.3.2_0").statusLabel());
        assertEquals("Active",
                new PortRow(new PortEntry("zlib", "1.3.1_0", true), null).statusLabel());
        assertEquals("Inactive",
                new PortRow(new PortEntry("zlib", "1.3.1_0", false), null).statusLabel());
    }

    @Test
    void labelsAndTooltipsFollowTheMessagesLocale() {
        Messages german = new Messages(java.util.Locale.GERMAN);
        PortRow outdated = new PortRow(new PortEntry("zlib", "1.3.1_0", true), "1.3.2_0");
        PortRow inactive = new PortRow(new PortEntry("aom", "3.15.1_0", false), null);

        assertEquals("Veraltet", outdated.statusLabel(german));
        assertEquals("Update verfügbar: 1.3.1_0 -> 1.3.2_0", outdated.dotTooltip(german));
        assertEquals("Inaktiv", inactive.statusLabel(german));
        assertEquals("Inaktiver Build für Rollback.", inactive.dotTooltip(german));
    }
}
