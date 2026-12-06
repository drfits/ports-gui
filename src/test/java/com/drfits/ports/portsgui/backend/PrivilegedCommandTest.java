package com.drfits.ports.portsgui.backend;

import com.drfits.ports.portsgui.core.MacPortsCommands;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PrivilegedCommandTest {

    private static final String PORT = "/opt/local/bin/port";

    @Test
    void joinsCommandsWithAnd() {
        String script = PrivilegedCommand.script(List.of(
                List.of(PORT, "selfupdate"),
                List.of(PORT, "upgrade", "outdated")));

        assertEquals(PORT + " selfupdate && " + PORT + " upgrade outdated", script);
    }

    @Test
    void quotesTokensTheShellWouldSplit() {
        assertEquals("'a b'", PrivilegedCommand.quote("a b"));
        assertEquals("'it'\\''s'", PrivilegedCommand.quote("it's"));
        assertEquals(PORT, PrivilegedCommand.quote(PORT));
    }

    @Test
    void sudoArgsUseNonNullInteractiveSudo() {
        List<String> args = PrivilegedCommand.sudoArgs(List.of(
                List.of(PORT, "upgrade", "zlib")));

        assertEquals(List.of("-n", "/bin/sh", "-c", PORT + " upgrade zlib"), args);
    }

    @Test
    void redirectedScriptExportsTheLocaleAndRecordsTheExitCode() {
        Path log = Path.of("/tmp/portsgui-test.log");

        String script = PrivilegedCommand.redirectedScript(List.of(
                List.of(PORT, "upgrade", "zlib")), log);

        assertEquals("export LC_ALL=C LANG=C; ( " + PORT
                + " upgrade zlib ) > '/tmp/portsgui-test.log' 2>&1; rc=$?; "
                + "echo \"__PORTSGUI_RC__=$rc\" >> '/tmp/portsgui-test.log'; exit $rc", script);
        assertThrows(IllegalArgumentException.class,
                () -> PrivilegedCommand.redirectedScript(List.of(List.of(PORT, "sync")), null));
    }

    @Test
    void osascriptArgIsOneAdministratorScript() {
        List<String> args = PrivilegedCommand.osascriptArgs(List.of(
                List.of(PORT, "uninstall", "--follow-dependencies", "zlib")));

        assertEquals(2, args.size());
        assertEquals("-e", args.get(0));
        assertEquals("do shell script \"" + PORT
                + " uninstall --follow-dependencies zlib\" with administrator privileges",
                args.get(1));
        assertEquals("/usr/bin/osascript", PrivilegedCommand.executable());
    }

    @Test
    void appleScriptStringIsEscaped() {
        String args = PrivilegedCommand.osascriptArgsForScript("echo \"hi\" \\c").get(1);

        assertTrue(args.contains("echo \\\"hi\\\" \\\\c"), args);
    }

    @Test
    void emptyCommandIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> PrivilegedCommand.script(List.of()));
        assertThrows(IllegalArgumentException.class,
                () -> PrivilegedCommand.line(List.of(PORT, " ")));
    }
}
