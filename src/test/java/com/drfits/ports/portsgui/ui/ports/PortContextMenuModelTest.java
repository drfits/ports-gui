package com.drfits.ports.portsgui.ui.ports;

import com.drfits.ports.portsgui.core.PortEntry;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PortContextMenuModelTest {

    private static final PortRow OUTDATED = row("zlib", "1.3.1_0", true, "1.3.2_0");
    private static final PortRow INACTIVE = row("aom", "3.15.1_0", false, null);
    private static final PortRow OUTDATED_INACTIVE = row("libpng", "1.6.40_0", false, "1.6.44_0");

    @Test
    void prototypeOrderAndTwoGroupSeparators() {
        List<PortContextMenuModel.Item> items =
                PortContextMenuModel.items(OUTDATED, true, true, false);

        assertEquals(List.of(
                PortContextMenuModel.Action.UPGRADE,
                PortContextMenuModel.Action.ACTIVATE,
                PortContextMenuModel.Action.UNINSTALL,
                PortContextMenuModel.Action.MARK,
                PortContextMenuModel.Action.COPY_NAME,
                PortContextMenuModel.Action.COPY_BUILD,
                PortContextMenuModel.Action.REVEAL),
                items.stream().map(PortContextMenuModel.Item::action).toList());
        assertFalse(items.get(0).separatorBefore());
        assertTrue(items.get(3).separatorBefore());
        assertTrue(items.get(6).separatorBefore());
    }

    @Test
    void upgradeIsHiddenWhenUpToDateAndCarriesTheVersionWhenKnown() {
        PortContextMenuModel.Item enabled = PortContextMenuModel.items(
                OUTDATED, true, true, false).get(0);
        assertEquals("ports.menu.upgradeTo", enabled.labelKey());
        assertEquals(List.of("1.3.2_0"), enabled.labelArgs());
        assertFalse(enabled.hidden());
        assertFalse(enabled.disabled());

        PortContextMenuModel.Item upToDate = PortContextMenuModel.items(
                INACTIVE, true, true, false).get(0);
        assertEquals("ports.menu.upgrade", upToDate.labelKey());
        assertTrue(upToDate.hidden());
        assertFalse(upToDate.disabled());
    }

    @Test
    void activateIsHiddenOnTheActiveBuildOnly() {
        PortContextMenuModel.Item active = PortContextMenuModel.items(
                OUTDATED, true, true, false).get(1);
        assertEquals("ports.menu.activate", active.labelKey());
        assertEquals(List.of("1.3.1_0"), active.labelArgs());
        assertTrue(active.hidden());
        assertFalse(active.disabled());

        PortContextMenuModel.Item inactive = PortContextMenuModel.items(
                INACTIVE, true, true, false).get(1);
        assertFalse(inactive.hidden());
        assertFalse(inactive.disabled());
    }

    @Test
    void markTogglesLabelAndHidesWhenTheRequestedScopeIsUnknown() {
        PortContextMenuModel.Item requested = PortContextMenuModel.items(
                OUTDATED, true, true, false).get(3);
        assertEquals("ports.menu.markDependency", requested.labelKey());

        PortContextMenuModel.Item dependency = PortContextMenuModel.items(
                OUTDATED, false, true, false).get(3);
        assertEquals("ports.menu.markApp", dependency.labelKey());
        assertFalse(dependency.hidden());
        assertFalse(dependency.disabled());

        PortContextMenuModel.Item unknown = PortContextMenuModel.items(
                OUTDATED, false, false, false).get(3);
        assertEquals("ports.menu.markApp", unknown.labelKey());
        assertTrue(unknown.hidden());
        assertFalse(unknown.disabled());
    }

    @Test
    void busyDisablesMutationsButKeepsCopyAndReveal() {
        List<PortContextMenuModel.Item> items =
                PortContextMenuModel.items(OUTDATED_INACTIVE, false, true, true);

        for (int i = 0; i < 4; i++) {
            assertTrue(items.get(i).disabled(), "item " + i + " stays visible but blocked");
            assertFalse(items.get(i).hidden(), "item " + i + " is still applicable");
        }
        assertFalse(items.get(4).disabled());
        assertFalse(items.get(5).disabled());
        assertFalse(items.get(6).disabled());
    }

    private static PortRow row(String name, String version, boolean active, String latest) {
        return new PortRow(new PortEntry(name, version, active), latest);
    }
}
