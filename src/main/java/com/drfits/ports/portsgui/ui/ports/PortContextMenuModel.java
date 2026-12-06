package com.drfits.ports.portsgui.ui.ports;

import java.util.ArrayList;
import java.util.List;

/**
 * Display-free description of the Installed-row context menu: order, groups, labels,
 * enablement and applicability. The controller renders it; tests assert the matrix without a
 * display.
 *
 * <p>Labels are message keys resolved when the menu opens, so a locale switch needs no listener.
 * {@code hidden} marks an action that does not apply to the row (upgrade when up to date, activate
 * when the build is active, mark when the requested scope is unknown) and is omitted from the menu,
 * per the macOS context-menu rule. {@code disabled} is the transient guard: a running read or
 * privileged operation keeps destructive/reversible actions visible but blocked.
 */
final class PortContextMenuModel {

    private PortContextMenuModel() {
    }

    enum Action {
        UPGRADE, ACTIVATE, UNINSTALL, MARK, COPY_NAME, COPY_BUILD, REVEAL
    }

    record Item(Action action, String labelKey, List<Object> labelArgs, boolean disabled,
                boolean hidden, boolean separatorBefore) {

        Item {
            labelArgs = labelArgs == null ? List.of() : List.copyOf(labelArgs);
        }
    }

    /**
     * @param requested      the port carries the MacPorts requested flag (My App)
     * @param requestedKnown the requested scope was read successfully; false hides the toggle
     * @param mutationBlocked a read or privileged operation is running
     */
    static List<Item> items(PortRow row, boolean requested, boolean requestedKnown,
                            boolean mutationBlocked) {
        if (row == null) {
            return List.of();
        }
        List<Item> items = new ArrayList<>(7);
        items.add(new Item(Action.UPGRADE,
                row.outdated() ? "ports.menu.upgradeTo" : "ports.menu.upgrade",
                row.outdated() ? List.of(row.latestVersion()) : List.of(),
                mutationBlocked, !row.outdated(), false));
        items.add(new Item(Action.ACTIVATE, "ports.menu.activate",
                List.of(row.port().version()), mutationBlocked, row.active(), false));
        items.add(new Item(Action.UNINSTALL, "ports.menu.uninstall", List.of(),
                mutationBlocked, false, false));
        items.add(new Item(Action.MARK,
                requested ? "ports.menu.markDependency" : "ports.menu.markApp", List.of(),
                mutationBlocked, !requestedKnown, true));
        items.add(new Item(Action.COPY_NAME, "ports.menu.copyName", List.of(), false, false, false));
        items.add(new Item(Action.COPY_BUILD, "ports.menu.copyBuild", List.of(), false, false,
                false));
        items.add(new Item(Action.REVEAL, "ports.menu.reveal", List.of(), false, false, true));
        return List.copyOf(items);
    }
}
