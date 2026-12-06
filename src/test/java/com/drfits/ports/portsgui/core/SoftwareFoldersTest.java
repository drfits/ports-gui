package com.drfits.ports.portsgui.core;

import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SoftwareFoldersTest {

    @Test
    void resolvesOnePortFolderUnderTheSoftwareRoot() {
        assertEquals(Optional.of(Path.of("/opt/local/var/macports/software/zlib")),
                SoftwareFolders.folderFor("zlib"));
        assertEquals(Optional.of(Path.of("/opt/local/var/macports/software/py311-requests")),
                SoftwareFolders.folderFor(" py311-requests "));
    }

    @Test
    void rejectsNamesThatCouldEscapeTheSoftwareRoot() {
        assertEquals(Optional.empty(), SoftwareFolders.folderFor(null));
        assertEquals(Optional.empty(), SoftwareFolders.folderFor(" "));
        assertEquals(Optional.empty(), SoftwareFolders.folderFor("../registry.db"));
        assertEquals(Optional.empty(), SoftwareFolders.folderFor("a/b"));
        assertEquals(Optional.empty(), SoftwareFolders.folderFor(".."));
        assertTrue(SoftwareFolders.folderFor("zlib").isPresent());
    }

    @Test
    void buildSpecifierKeepsOneSpaceBeforeTheVersion() {
        assertEquals("zlib @1.3.1_0", SoftwareFolders.specifier("zlib", "1.3.1_0"));
        assertEquals("aom @3.15.1_0+gpl2", SoftwareFolders.specifier(" aom ", " 3.15.1_0+gpl2 "));
    }
}
