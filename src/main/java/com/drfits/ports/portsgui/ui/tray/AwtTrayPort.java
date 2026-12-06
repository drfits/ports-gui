package com.drfits.ports.portsgui.ui.tray;

import java.awt.AWTException;
import java.awt.GraphicsEnvironment;
import java.awt.MenuItem;
import java.awt.PopupMenu;
import java.awt.SystemTray;
import java.awt.TrayIcon;
import java.util.Objects;

/**
 * {@code java.awt.SystemTray} adapter. All calls arrive on the tray executor; the class
 * never touches JavaFX state and never runs on the FX thread.
 */
public final class AwtTrayPort implements TrayPort {

    private static final int ICON_SIZE = 36;
    /**
     * {@code TrayIcon} scales the 36 px glyph to the menu-bar height. Package-private so a
     * headless test can assert the call site is wired without touching the AWT toolkit.
     */
    static final boolean ICON_AUTO_SIZE = true;
    /** AWT uses the single-dash item as the popup separator. */
    private static final String SEPARATOR = "-";

    private TrayIcon icon;
    private PopupMenu popup;
    private MenuItem summaryItem;
    private MenuItem conflictsItem;
    private MenuItem checkItem;
    private MenuItem updateAllItem;
    private MenuItem prefetchItem;
    private MenuItem searchItem;
    private MenuItem openItem;
    private MenuItem showLogItem;
    private MenuItem topSeparator;
    private MenuItem bottomSeparator;
    private MenuItem quitItem;
    private String structure;
    private boolean showLogShown;

    @Override
    public boolean available() {
        try {
            return !GraphicsEnvironment.isHeadless() && SystemTray.isSupported();
        } catch (Throwable unavailable) {
            return false;
        }
    }

    /**
     * Initialises the shared AWT toolkit on the calling (main) thread. macOS deadlocks when the
     * FX thread (Dock icon) and the tray thread both trigger
     * {@code GraphicsEnvironment.LocalGE} class initialisation; the stage then stays transparent
     * and frozen because it never receives its first paint. One guarded pass before the tray
     * executor starts avoids that race.
     */
    static void warmUp() {
        try {
            if (GraphicsEnvironment.isHeadless()) {
                return;
            }
            GraphicsEnvironment.getLocalGraphicsEnvironment();
            SystemTray.isSupported();
        } catch (Throwable unavailable) {
            // Warm-up is best effort: the adapters degrade to no menu-bar icon.
        }
    }

    @Override
    public void install(TrayModel model, TrayCallbacks callbacks) {
        Objects.requireNonNull(model, "model");
        Objects.requireNonNull(callbacks, "callbacks");
        dispose();

        TrayIcon created = new TrayIcon(TrayIconFactory.monochrome(ICON_SIZE), model.tooltip());
        created.setImageAutoSize(ICON_AUTO_SIZE);
        summaryItem = readOnlyItem("");
        conflictsItem = readOnlyItem("");
        checkItem = item("", callbacks.checkForUpdates());
        updateAllItem = item("", callbacks.updateAll());
        prefetchItem = item("", callbacks.prefetch());
        searchItem = item("", callbacks.search());
        openItem = item("", callbacks.open());
        showLogItem = item("", callbacks.showLog());
        topSeparator = new MenuItem(SEPARATOR);
        bottomSeparator = new MenuItem(SEPARATOR);
        quitItem = item("", callbacks.quit());
        popup = new PopupMenu();
        apply(model);

        created.setPopupMenu(popup);
        try {
            SystemTray.getSystemTray().add(created);
        } catch (AWTException failure) {
            throw new IllegalStateException("Could not add the menu-bar icon", failure);
        }
        icon = created;
    }

    @Override
    public void update(TrayModel model) {
        TrayIcon current = icon;
        if (current != null && model != null) {
            current.setToolTip(model.tooltip());
            apply(model);
        }
    }

    /** Labels, enabled state and structure; always on the tray executor. */
    private void apply(TrayModel model) {
        TrayModel.Labels labels = model.labels();
        TrayModel.Summary summary = model.summary();
        setLabel(summaryItem, summary.statusLine());
        setLabel(conflictsItem, summary.conflictLine());
        setLabel(checkItem, labels.check());
        setLabel(updateAllItem, summary.updateAllLine());
        setLabel(prefetchItem, labels.prefetch());
        setLabel(searchItem, labels.search());
        setLabel(openItem, labels.open());
        setLabel(showLogItem, labels.showLog());
        setLabel(quitItem, labels.quit());
        if (checkItem != null) {
            checkItem.setEnabled(summary.actionsEnabled());
        }
        if (updateAllItem != null) {
            updateAllItem.setEnabled(summary.updateAllEnabled());
        }
        if (prefetchItem != null) {
            prefetchItem.setEnabled(summary.actionsEnabled());
        }
        if (searchItem != null) {
            searchItem.setEnabled(summary.actionsEnabled());
        }
        showLogShown = model.showLog();
        String next = structureOf(model);
        if (!next.equals(structure)) {
            structure = next;
            rebuild(summary);
        }
    }

    /** Stable signature of the conditional items; a label change alone keeps the menu as is. */
    private static String structureOf(TrayModel model) {
        TrayModel.Summary summary = model.summary();
        return (summary.statusVisible() ? "S" : "-")
                + (summary.conflictVisible() ? "C" : "-")
                + (model.showLog() ? "L" : "-");
    }

    /** Re-adds the same item instances so listeners survive a structure change. */
    private void rebuild(TrayModel.Summary summary) {
        PopupMenu menu = popup;
        if (menu == null) {
            return;
        }
        menu.removeAll();
        if (summary.statusVisible()) {
            menu.add(summaryItem);
        }
        if (summary.conflictVisible()) {
            menu.add(conflictsItem);
        }
        menu.add(topSeparator);
        menu.add(openItem);
        menu.add(checkItem);
        menu.add(updateAllItem);
        menu.add(prefetchItem);
        menu.add(searchItem);
        if (showLogShown) {
            menu.add(showLogItem);
        }
        menu.add(bottomSeparator);
        menu.add(quitItem);
    }

    @Override
    public void dispose() {
        TrayIcon current = icon;
        icon = null;
        popup = null;
        summaryItem = null;
        conflictsItem = null;
        checkItem = null;
        updateAllItem = null;
        prefetchItem = null;
        searchItem = null;
        openItem = null;
        showLogItem = null;
        topSeparator = null;
        bottomSeparator = null;
        quitItem = null;
        structure = null;
        showLogShown = false;
        if (current == null) {
            return;
        }
        try {
            SystemTray.getSystemTray().remove(current);
        } catch (Throwable ignored) {
            // Headless host or a dying display: nothing left to remove.
        }
    }

    private static void setLabel(MenuItem item, String label) {
        if (item != null && label != null && !label.isBlank()) {
            item.setLabel(label);
        }
    }

    /** Status lines are informational: they never run an action. */
    private static MenuItem readOnlyItem(String label) {
        MenuItem item = new MenuItem(label);
        item.setEnabled(false);
        return item;
    }

    private static MenuItem item(String label, Runnable action) {
        MenuItem item = new MenuItem(label);
        item.addActionListener(event -> action.run());
        return item;
    }
}
