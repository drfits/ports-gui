package com.drfits.ports.portsgui.ui.operation;

import com.drfits.ports.portsgui.core.MessageRef;
import com.drfits.ports.portsgui.core.Messages;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** AC-4: target reference to concise action name, including install-new and Guard repair. */
class OperationTitlesTest {

    @Test
    void everyTargetMapsToItsConciseActionName() {
        Map<String, String> expected = Map.ofEntries(
                Map.entry("operation.uninstallVersion", "Uninstall Port"),
                Map.entry("operation.upgrade", "Upgrade Port"),
                Map.entry("operation.clean", "Clean Disk Space"),
                Map.entry("operation.activate", "Activate Port"),
                Map.entry("operation.updateAll", "Update Ports"),
                Map.entry("operation.updateCheck", "Check for Updates"),
                Map.entry("operation.prefetch", "Download Updates"),
                Map.entry("operation.applyVariants", "Apply Variants"),
                Map.entry("operation.install", "Install"),
                Map.entry("operation.installNew", "Install"),
                Map.entry("operation.migrate", "Migrate Ports"),
                Map.entry("operation.select", "Select Version"),
                Map.entry("guard.health.repair", "Repair Broken Ports"));
        for (Map.Entry<String, String> entry : expected.entrySet()) {
            assertEquals(entry.getValue(), OperationTitles.action(MessageRef.of(entry.getKey()))
                    .format(Messages.english()), entry.getKey());
        }
        assertEquals("operation.action.install",
                OperationTitles.actionKey("operation.installNew"));
        assertEquals("guard.action.repair",
                OperationTitles.actionKey("guard.health.repair"));
    }

    @Test
    void unknownEmptyAndNullTargetsKeepTheirText() {
        assertNull(OperationTitles.actionKey("operation.unknown"));
        assertNull(OperationTitles.actionKey(""));
        assertNull(OperationTitles.actionKey(null));
        MessageRef unknown = MessageRef.of("operation.unknown", "aom");
        assertEquals(unknown, OperationTitles.action(unknown));
        assertEquals("", OperationTitles.action(MessageRef.empty())
                .format(Messages.english()));
        assertEquals(MessageRef.empty(), OperationTitles.action(null));
    }
}
