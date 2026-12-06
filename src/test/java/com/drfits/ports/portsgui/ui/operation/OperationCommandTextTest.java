package com.drfits.ports.portsgui.ui.operation;

import com.drfits.ports.portsgui.core.MacPortsStatus;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** AC-5: one ellipsized mono line that carries the exact argv, chains joined with {@code &&}. */
class OperationCommandTextTest {

    private static final String PORT = "/opt/local/bin/port";

    @Test
    void singleCommandKeepsTheProbedPath() {
        assertEquals("/opt/local/bin/port sync",
                OperationCommandText.format(PORT, List.of(List.of("sync"))));
    }

    @Test
    void chainsJoinWithAmpersands() {
        List<List<String>> chain = List.of(
                List.of("-N", "reclaim"),
                List.of("-N", "uninstall", "leaves"));
        assertEquals("/opt/local/bin/port -N reclaim && /opt/local/bin/port -N uninstall leaves",
                OperationCommandText.format(PORT, chain));
    }

    @Test
    void blankExecutableFallsBackToPort() {
        assertEquals("port -q installed",
                OperationCommandText.format("", List.of(List.of("-q", "installed"))));
        assertEquals("port sync", OperationCommandText.format(null, List.of(List.of("sync"))));
    }

    @Test
    void emptyOrNullCommandsRenderNothing() {
        assertEquals("", OperationCommandText.format(PORT, List.of()));
        assertEquals("", OperationCommandText.format(PORT, null));
        assertEquals("", OperationCommandText.format(PORT, Arrays.asList(
                (List<String>) null, List.of(), List.of(" ", ""))));
    }

    @Test
    void executableComesFromTheProbedStatus() {
        assertEquals(PORT, OperationCommandText.executable(
                new MacPortsStatus.Available("2.12.7", Path.of(PORT))));
        assertEquals("port", OperationCommandText.executable(new MacPortsStatus.NotFound()));
        assertEquals("port", OperationCommandText.executable(new MacPortsStatus.Failed("boom")));
        assertEquals("port", OperationCommandText.executable(null));
    }
}
