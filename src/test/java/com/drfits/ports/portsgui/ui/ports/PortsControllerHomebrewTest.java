package com.drfits.ports.portsgui.ui.ports;

import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PortsControllerHomebrewTest {

    private static final Set<String> BINARIES = Set.of("zlib", "clang-20", "git");

    @Test
    void exactBinaryNamesMatch() {
        assertTrue(PortsController.homebrewConflict("zlib", BINARIES));
        assertTrue(PortsController.homebrewConflict("git", BINARIES));
    }

    @Test
    void versionAndCommandSuffixesBelongToThePort() {
        assertTrue(PortsController.homebrewConflict("clang", BINARIES));
        assertTrue(PortsController.homebrewConflict("git", Set.of("git-credential-osxkeychain")));
    }

    @Test
    void unrelatedOrPrefixOnlyNamesDoNotMatch() {
        assertFalse(PortsController.homebrewConflict("aom", BINARIES));
        assertFalse(PortsController.homebrewConflict("cli", BINARIES));
        assertFalse(PortsController.homebrewConflict("zlib", Set.of()));
        assertFalse(PortsController.homebrewConflict("", BINARIES));
        assertFalse(PortsController.homebrewConflict(null, BINARIES));
    }
}
