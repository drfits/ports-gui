package com.drfits.ports.portsgui.core;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PortDetailsTest {

    @Test
    void portInfoNormalizesNulls() {
        assertEquals(new PortInfo("", ""), new PortInfo(null, null));
        assertEquals(new PortInfo("https://x", "summary"),
                new PortInfo("  https://x  ", "  summary  "));
    }

    @Test
    void dependenciesAreCopiedDeduplicatedAndCombined() {
        List<String> build = new ArrayList<>(List.of("cmake", "xz", "cmake"));
        PortDependencies deps = new PortDependencies(build, List.of("libpng", "xz"));

        build.add("mutated");

        assertEquals(List.of("cmake", "xz"), deps.build());
        assertEquals(List.of("libpng", "xz"), deps.runtime());
        assertEquals(List.of("cmake", "xz", "libpng"), deps.all());
    }

    @Test
    void detailsCopyTheirLists() {
        List<PortVariant> variants = new ArrayList<>(List.of(
                new PortVariant("universal", "both architectures", true)));
        List<String> dependents = new ArrayList<>(List.of("libpng"));
        PortDetails details = new PortDetails(
                new PortInfo("", ""),
                new PortDependencies(List.of(), List.of()),
                variants,
                dependents);

        variants.clear();
        dependents.clear();

        assertEquals(1, details.variants().size());
        assertEquals(List.of("libpng"), details.dependents());
    }

    @Test
    void emptyDetailsAreNeutral() {
        PortDetails details = PortDetails.empty();

        assertEquals(new PortInfo("", ""), details.info());
        assertTrue(details.dependencies().all().isEmpty());
        assertTrue(details.variants().isEmpty());
        assertTrue(details.dependents().isEmpty());
        assertTrue(details.installedVersions().isEmpty());
    }

    @Test
    void fourArgumentConstructorHasNoInstalledVersions() {
        PortDetails details = new PortDetails(new PortInfo("", ""),
                new PortDependencies(List.of(), List.of()), List.of(), List.of());

        assertTrue(details.installedVersions().isEmpty());
    }

    @Test
    void installedVersionsAreCopied() {
        List<PortEntry> versions = new ArrayList<>(List.of(
                new PortEntry("aom", "3.15.1_0", false),
                new PortEntry("aom", "3.15.3_0", true)));
        PortDetails details = new PortDetails(new PortInfo("", ""),
                new PortDependencies(List.of(), List.of()), List.of(), List.of(), versions);

        versions.clear();

        assertEquals(2, details.installedVersions().size());
        assertTrue(details.installedVersions().get(1).active());
    }

    @Test
    void installedVersionsDropNullsAndAreCapped() {
        List<PortEntry> versions = new ArrayList<>();
        versions.add(null);
        for (int i = 0; i < 150; i++) {
            versions.add(new PortEntry("aom", i + "_0", i == 149));
        }

        PortDetails details = new PortDetails(new PortInfo("", ""),
                new PortDependencies(List.of(), List.of()), List.of(), List.of(), versions);

        assertEquals(PortDetails.MAX_INSTALLED_VERSIONS, details.installedVersions().size());
        assertEquals("0_0", details.installedVersions().get(0).version());
    }

    @Test
    void variantRejectsBlankNamesAndNormalizesDescriptions() {
        assertThrows(IllegalArgumentException.class, () -> new PortVariant(" ", "x", false));
        assertEquals("", new PortVariant("gpl2", null, false).description());
    }
}
