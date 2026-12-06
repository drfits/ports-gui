package com.drfits.ports.portsgui.core;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InstallPreviewTest {

    @Test
    void reportsInstalledStateAndActiveVersion() {
        InstallPreview preview = new InstallPreview("zlib", "1.3.2",
                List.of("archivers"), List.of("ryandesign"), List.of("darwin"), "1.2 MB",
                details(List.of(
                        new PortEntry("zlib", "1.3.1_0", false),
                        new PortEntry("zlib", "1.3.2_0", true))));

        assertTrue(preview.installed());
        assertEquals("1.3.2_0", preview.installedVersion());
        assertEquals("1.3.2", preview.version());
        assertEquals("zlib", preview.info().license());
    }

    @Test
    void notInstalledHasNoInstalledVersion() {
        InstallPreview preview = new InstallPreview("libpng", "1.6.44",
                List.of(), List.of(), List.of(), "",
                details(List.of()));

        assertFalse(preview.installed());
        assertEquals("", preview.installedVersion());
        assertNull(preview.activeEntry());
    }

    @Test
    void listsAreCopiedAndBounded() {
        List<String> categories = new ArrayList<>();
        for (int i = 0; i < InstallPreview.MAX_ITEMS + 5; i++) {
            categories.add("cat" + i);
        }
        InstallPreview preview = new InstallPreview("x", "", categories, null, null, null, null);

        assertEquals(InstallPreview.MAX_ITEMS, preview.categories().size());
        assertEquals(List.of(), preview.maintainers());
        assertEquals("", preview.installSize());
    }

    private static PortDetails details(List<PortEntry> versions) {
        return new PortDetails(new PortInfo("https://example.org", "summary", "zlib"),
                new PortDependencies(List.of(), List.of()),
                List.of(new PortVariant("universal", "", true)), List.of(), versions);
    }
}
