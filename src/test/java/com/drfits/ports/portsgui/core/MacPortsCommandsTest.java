package com.drfits.ports.portsgui.core;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

class MacPortsCommandsTest {

    @Test
    void readCommandsAreQuietExceptVersion() {
        // -q strips the "Version:" prefix, so version runs unquiet on purpose.
        assertEquals(List.of("version"), MacPortsCommands.version());
        assertEquals(List.of("-q", "installed"), MacPortsCommands.installed());
        assertEquals(List.of("-q", "installed", "requested"), MacPortsCommands.installedRequested());
        assertEquals(List.of("-q", "installed", "active"), MacPortsCommands.installedActive());
        assertEquals(List.of("-q", "installed", "aom"), MacPortsCommands.installedFor("aom"));
        assertEquals(List.of("-q", "outdated"), MacPortsCommands.outdated());
        assertEquals(List.of("-q", "select", "--summary"), MacPortsCommands.selectSummary());
    }

    @Test
    void diagnosticsAreReadOnlyAndRepairIsTheMutatingCommand() {
        // MacPorts 2.12 has no rev-upgrade --check; diagnose is the only read-only check.
        assertEquals(List.of("diagnose"), MacPortsCommands.diagnose());
        assertEquals(List.of("rev-upgrade"), MacPortsCommands.revUpgrade());
    }

    @Test
    void mutatingCommandsNameTheirTargets() {        assertEquals(List.of("fetch", "outdated"), MacPortsCommands.fetchOutdated());
        assertEquals(List.of("selfupdate"), MacPortsCommands.selfupdate());
        assertEquals(List.of("sync"), MacPortsCommands.sync());
        assertEquals(List.of("upgrade", "outdated"), MacPortsCommands.upgradeOutdated());
        assertEquals(List.of("upgrade", "zlib"), MacPortsCommands.upgrade("zlib"));
        assertEquals(List.of("activate", "zlib", "@1.3.1_0+universal"),
                MacPortsCommands.activate("zlib", "1.3.1_0+universal"));
        assertEquals(List.of("uninstall", "--follow-dependencies", "zlib"),
                MacPortsCommands.uninstall("zlib"));
        assertEquals(List.of("-N", "reclaim"), MacPortsCommands.reclaim());
        assertEquals(List.of("-N", "uninstall", "leaves"), MacPortsCommands.uninstallLeaves());
        assertEquals(List.of("-N", "migrate"), MacPortsCommands.migrate());
        assertEquals(List.of("setrequested", "zlib"), MacPortsCommands.setRequested("zlib"));
        assertEquals(List.of("unsetrequested", "zlib"),
                MacPortsCommands.unsetRequested("zlib"));
    }

    @Test
    void cleanCommandsIncludeReclaimOnceAndLeavesOnlyWhenSelected() {
        assertEquals(List.of(), MacPortsCommands.cleanCommands(false, false));
        assertEquals(List.of(List.of("-N", "reclaim")),
                MacPortsCommands.cleanCommands(true, false));
        assertEquals(List.of(List.of("-N", "uninstall", "leaves")),
                MacPortsCommands.cleanCommands(false, true));
        assertEquals(List.of(List.of("-N", "reclaim"), List.of("-N", "uninstall", "leaves")),
                MacPortsCommands.cleanCommands(true, true));
    }

    @Test
    void activateAcceptsAnAlreadyPrefixedVersion() {        assertEquals(List.of("activate", "zlib", "@1.3.1_0"), MacPortsCommands.activate("zlib",
                "@1.3.1_0"));
    }

    @Test
    void oneBuildUninstallNeverFollowsDependencies() {
        assertEquals(List.of("uninstall", "aom", "@3.15.1_0"),
                MacPortsCommands.uninstallVersion("aom", "3.15.1_0"));
        assertEquals(List.of("uninstall", "ffmpeg", "@6.1_0+universal"),
                MacPortsCommands.uninstallVersion("ffmpeg", "@6.1_0+universal"));
        assertEquals(List.of("uninstall", "aom", "@3.15.1_0"),
                MacPortsCommands.uninstallVersion("aom", " 3.15.1_0 "));
    }

    @Test
    void multiVariantUninstallKeepsOrderAndNeverFollowsDependencies() {
        List<String> argv = MacPortsCommands.uninstallVersion("ffmpeg",
                "9.0.2_3+gpl2+nonfree+vmaf");
        assertEquals(List.of("uninstall", "ffmpeg", "@9.0.2_3+gpl2+nonfree+vmaf"), argv);
        assertFalse(argv.contains("--follow-dependencies"));
    }

    @Test
    void selectSetBuildsOneGroupAndChoiceIncludingNone() {
        assertEquals(List.of("select", "--set", "python", "python313"),
                MacPortsCommands.selectSet("python", "python313"));
        assertEquals(List.of("select", "--set", "python", "none"),
                MacPortsCommands.selectSet(" python ", " none "));
        assertEquals(List.of("select", "--set", "pygments", "py314-pygments"),
                MacPortsCommands.selectSet("pygments", "py314-pygments"));
    }

    @Test
    void searchIsNameOnlyAndExact() {
        assertEquals(List.of("-q", "search", "--name", "--exact", "zlib"),
                MacPortsCommands.searchExact("zlib"));
    }

    @Test
    void searchDetailedAsksForNameAndDescriptionWithoutQuietMode() {
        assertEquals(List.of("search", "--name", "--description", "--line", "zlib"),
                MacPortsCommands.searchDetailed(" zlib "));
    }

    @Test
    void infoLicenseAsksForOneField() {
        assertEquals(List.of("-q", "info", "--license", "curl"),
                MacPortsCommands.infoLicense("curl"));
    }

    @Test
    void infoLongDescriptionAsksForOneQuietField() {
        assertEquals(List.of("-q", "info", "--long_description", "git"),
                MacPortsCommands.infoLongDescription(" git "));
    }

    @Test
    void infoPassesTheName() {
        assertEquals(List.of("-q", "info", "zlib"), MacPortsCommands.info("zlib"));
    }

    @Test
    void inspectorCommandsAskForSpecificFields() {
        assertEquals(List.of("-q", "info", "--homepage", "--description", "zlib"),
                MacPortsCommands.infoFields("zlib"));
        assertEquals(List.of("-q", "deps", "zlib"), MacPortsCommands.deps("zlib"));
        assertEquals(List.of("-q", "variants", "zlib"), MacPortsCommands.variants("zlib"));
        assertEquals(List.of("-q", "dependents", "zlib"), MacPortsCommands.dependents("zlib"));
    }

    @Test
    void installPreviewAsksForOneIndexBackedRow() {
        assertEquals(List.of("-q", "info", "--index", "--line", "--version", "--categories",
                        "--maintainers", "--platforms", "--homepage", "--license", "--description",
                        "zlib"),
                MacPortsCommands.infoPreview(" zlib "));
        assertEquals(List.of("-q", "contents", "--size", "--units", "B", "zlib"),
                MacPortsCommands.contentsSize("zlib"));
    }

    @Test
    void installWithVariantsAddsBeforeRemovals() {
        assertEquals(List.of("install", "ffmpeg", "+gpl3", "+nonfree", "-jack", "-x11"),
                MacPortsCommands.installWithVariants("ffmpeg",
                        List.of(" gpl3 ", "+nonfree"), List.of("jack", "-x11")));
        assertEquals(List.of("install", "zlib"),
                MacPortsCommands.installWithVariants("zlib", List.of(), List.of()));
        assertEquals(List.of("install", "zlib", "+universal"),
                MacPortsCommands.installWithVariants("zlib", List.of(" ", "universal"), null));
    }

    @Test
    void upgradeWithVariantsKeepsTheSameOrder() {
        assertEquals(List.of("upgrade", "zlib", "+universal", "-x11"),
                MacPortsCommands.upgradeWithVariants("zlib",
                        List.of("universal"), List.of("x11")));
        assertEquals(List.of("upgrade", "zlib"),
                MacPortsCommands.upgradeWithVariants("zlib", List.of(), List.of()));
    }

    @Test
    void blankNamesAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> MacPortsCommands.info("  "));
        assertThrows(IllegalArgumentException.class, () -> MacPortsCommands.searchExact(null));
        assertThrows(IllegalArgumentException.class, () -> MacPortsCommands.searchDetailed(" "));
        assertThrows(IllegalArgumentException.class, () -> MacPortsCommands.upgrade(" "));
        assertThrows(IllegalArgumentException.class, () -> MacPortsCommands.activate("zlib", ""));
        assertThrows(IllegalArgumentException.class, () -> MacPortsCommands.infoFields(""));
        assertThrows(IllegalArgumentException.class, () -> MacPortsCommands.deps(null));
        assertThrows(IllegalArgumentException.class, () -> MacPortsCommands.variants(" "));
        assertThrows(IllegalArgumentException.class, () -> MacPortsCommands.dependents(""));
        assertThrows(IllegalArgumentException.class, () -> MacPortsCommands.infoPreview(" "));
        assertThrows(IllegalArgumentException.class, () -> MacPortsCommands.contentsSize(null));
        assertThrows(IllegalArgumentException.class,
                () -> MacPortsCommands.installWithVariants(" ", List.of(), List.of()));
        assertThrows(IllegalArgumentException.class,
                () -> MacPortsCommands.installedFor(" "));
        assertThrows(IllegalArgumentException.class,
                () -> MacPortsCommands.uninstallVersion("aom", " "));
        assertThrows(IllegalArgumentException.class,
                () -> MacPortsCommands.activate("aom", "3.15.1 0"));
        assertThrows(IllegalArgumentException.class,
                () -> MacPortsCommands.uninstallVersion("aom", "@3.15.1 0"));
    }

    @Test
    void categoryBrowseRepeatsTheFlagOneCategoryAtATime() {
        assertEquals(List.of("search", "--category", "devel", "--category", "lang",
                        "--name", "--description", "--line"),
                MacPortsCommands.categoryBrowse(List.of("devel", "lang")));
        assertEquals(List.of("search", "--category", "sysutils", "--category", "archivers",
                        "--name", "--description", "--line"),
                MacPortsCommands.categoryBrowse(List.of("sysutils", "archivers")));
        assertThrows(IllegalArgumentException.class,
                () -> MacPortsCommands.categoryBrowse(List.of()));
        assertThrows(IllegalArgumentException.class,
                () -> MacPortsCommands.categoryBrowse(null));
        assertThrows(IllegalArgumentException.class,
                () -> MacPortsCommands.categoryBrowse(List.of("devel", " ")));
        assertThrows(IllegalArgumentException.class,
                () -> MacPortsCommands.categoryBrowse(List.of("--devel")));
        assertThrows(IllegalArgumentException.class,
                () -> MacPortsCommands.categoryBrowse(List.of("de vel")));
    }

    @Test
    void selectTokensRejectFlagsWhitespaceAndBlanks() {
        assertThrows(IllegalArgumentException.class, () -> MacPortsCommands.selectSet(" ", "none"));
        assertThrows(IllegalArgumentException.class, () -> MacPortsCommands.selectSet("python", ""));
        assertThrows(IllegalArgumentException.class,
                () -> MacPortsCommands.selectSet("-q", "none"));
        assertThrows(IllegalArgumentException.class,
                () -> MacPortsCommands.selectSet("python", "--set"));
        assertThrows(IllegalArgumentException.class,
                () -> MacPortsCommands.selectSet("python 3", "none"));
        assertThrows(IllegalArgumentException.class,
                () -> MacPortsCommands.selectSet("python", "python 314"));
    }
}
