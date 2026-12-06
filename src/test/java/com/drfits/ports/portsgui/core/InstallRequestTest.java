package com.drfits.ports.portsgui.core;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InstallRequestTest {

    private static final Messages EN = Messages.english();

    @Test
    void upgradeCarriesTheResolvedVersionSelectionAndVariants() {
        InstallRequest request = InstallRequest.upgrade("zlib", "1.3.2_0",
                VariantTokens.of(List.of("universal"), List.of("x11")),
                List.of("universal", "quartz"), EN);

        assertEquals(List.of("upgrade", "zlib", "+universal", "-x11"), request.argv());
        assertEquals(List.of("universal", "quartz"), request.selection());
        assertEquals("Install zlib", request.title());
        assertEquals("zlib @1.3.2_0", request.buildLine());
        assertEquals("sudo /opt/local/bin/port upgrade zlib +universal -x11",
                request.commandLine("/opt/local/bin/port"));
        assertEquals("operation.install", request.titleRef().parts().get(0).key());
        assertFalse(request.variantChange(), "a version upgrade is not a variant change");
    }

    @Test
    void variantChangeNamesTheBaseBuildAndKeepsTheCheckedSetInArgv() {
        InstallRequest request = InstallRequest.install("qBittorrent", "5.3.0_1+gui",
                VariantTokens.of(List.of("webui"), List.of("gui")),
                List.of("webui"), EN);

        assertEquals(List.of("install", "qBittorrent", "+webui", "-gui"), request.argv());
        assertEquals("qBittorrent @5.3.0_1", request.buildLine(),
                "the CLI variant suffix is dropped and the build appears once");
        assertEquals("sudo /opt/local/bin/port install qBittorrent +webui -gui",
                request.commandLine("/opt/local/bin/port"));
        assertEquals("Apply Variants to qBittorrent", request.title());
        assertEquals("dialog.operation.variants.title",
                request.dialogTitleRef().parts().get(0).key());
        assertEquals("operation.applyVariants", request.titleRef().parts().get(0).key());
        assertTrue(request.variantChange());
    }

    @Test
    void installPreviewUsesTheInstallTitleAndPortInstall() {
        InstallRequest request = InstallRequest.installPreview("libpng", "1.6.44",
                VariantTokens.of(List.of("universal"), List.of()),
                List.of("universal"), EN);

        assertEquals(List.of("install", "libpng", "+universal"), request.argv());
        assertEquals("Install libpng", request.title());
        assertEquals("libpng @1.6.44", request.buildLine());
        assertFalse(request.variantChange());
    }

    @Test
    void pureVersionUpgradeHasAnEmptyDeltaAndAnInstallTitle() {
        InstallRequest request = InstallRequest.upgrade("zlib", "1.3.2_0",
                VariantTokens.empty(), List.of("universal"), EN);

        assertTrue(request.variants().isEmpty());
        assertEquals(List.of("upgrade", "zlib"), request.argv());
        assertEquals("zlib @1.3.2_0", request.buildLine());
        assertEquals("dialog.operation.install.title",
                request.dialogTitleRef().parts().get(0).key());
    }

    @Test
    void blankVersionNeverLeavesADanglingAtSign() {
        InstallRequest request = InstallRequest.install("zlib", "",
                VariantTokens.empty(), List.of(), EN);

        assertEquals("Apply Variants to zlib", request.title());
        assertEquals("zlib", request.buildLine());
        assertEquals("sudo port install zlib", request.commandLine(""));
    }
}
