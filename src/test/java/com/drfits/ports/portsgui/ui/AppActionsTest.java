package com.drfits.ports.portsgui.ui;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Late-binding contract: unbound is silent, last bind wins, each call runs once. */
class AppActionsTest {

    @Test
    void unboundCallsAreSilentNoOps() {
        AppActions actions = new AppActions();

        actions.checkForUpdates();
        actions.prefetchUpdates();
    }

    @Test
    void boundHandlersReceiveTheCallExactlyOnce() {
        AppActions actions = new AppActions();
        AtomicInteger checks = new AtomicInteger();
        AtomicInteger prefetches = new AtomicInteger();
        actions.bind(checks::incrementAndGet, prefetches::incrementAndGet);

        actions.checkForUpdates();
        actions.prefetchUpdates();

        assertEquals(1, checks.get());
        assertEquals(1, prefetches.get());
    }

    @Test
    void rebindingReplacesThePreviousHandler() {
        AppActions actions = new AppActions();
        AtomicInteger first = new AtomicInteger();
        AtomicInteger second = new AtomicInteger();
        actions.bind(first::incrementAndGet, first::incrementAndGet);
        actions.bind(second::incrementAndGet, second::incrementAndGet);

        actions.checkForUpdates();
        actions.prefetchUpdates();

        assertEquals(0, first.get());
        assertEquals(2, second.get());
    }

    @Test
    void bindingNullDisablesTheAction() {
        AppActions actions = new AppActions();
        AtomicInteger calls = new AtomicInteger();
        actions.bind(calls::incrementAndGet, calls::incrementAndGet);
        actions.bind(null, null);

        actions.checkForUpdates();
        actions.prefetchUpdates();

        assertEquals(0, calls.get());
    }

    @Test
    void showOperationLogIsBoundIndependently() {
        AppActions actions = new AppActions();
        AtomicInteger checks = new AtomicInteger();
        AtomicInteger shown = new AtomicInteger();
        actions.bind(checks::incrementAndGet, null, shown::incrementAndGet);

        actions.showOperationLog();

        assertEquals(1, shown.get());
        assertEquals(0, checks.get());
    }

    @Test
    void twoArgumentBindDisablesShowOperationLog() {
        AppActions actions = new AppActions();
        AtomicInteger shown = new AtomicInteger();
        actions.bind(null, null, shown::incrementAndGet);
        actions.bind(null, null);

        actions.showOperationLog();

        assertEquals(0, shown.get());
    }

    @Test
    void unboundPortsAndAboutActionsAreSilentNoOps() {
        AppActions actions = new AppActions();

        actions.cleanDiskSpace();
        actions.updateAll();
        actions.upgradeSelected();
        actions.activateSelected();
        actions.uninstallSelected();
        actions.focusSearch();
        actions.about();
    }

    @Test
    void bindPortsWiresEachHandlerIndependently() {
        AppActions actions = new AppActions();
        AtomicInteger clean = new AtomicInteger();
        AtomicInteger updateAll = new AtomicInteger();
        AtomicInteger upgrade = new AtomicInteger();
        AtomicInteger activate = new AtomicInteger();
        AtomicInteger uninstall = new AtomicInteger();
        AtomicInteger focus = new AtomicInteger();
        actions.bindPorts(clean::incrementAndGet, updateAll::incrementAndGet,
                upgrade::incrementAndGet, activate::incrementAndGet, uninstall::incrementAndGet,
                focus::incrementAndGet);

        actions.cleanDiskSpace();
        actions.updateAll();
        actions.upgradeSelected();
        actions.activateSelected();
        actions.uninstallSelected();
        actions.focusSearch();

        assertEquals(1, clean.get());
        assertEquals(1, updateAll.get());
        assertEquals(1, upgrade.get());
        assertEquals(1, activate.get());
        assertEquals(1, uninstall.get());
        assertEquals(1, focus.get());
    }

    @Test
    void aboutIsBoundIndependentlyAndNullDisablesIt() {
        AppActions actions = new AppActions();
        AtomicInteger about = new AtomicInteger();
        actions.bindAbout(about::incrementAndGet);

        actions.about();
        assertEquals(1, about.get());

        actions.bindAbout(null);
        actions.about();
        assertEquals(1, about.get());
    }

    @Test
    void trayToggleReachesTheBoundLifecycleAndUnboundIsSilent() {
        AppActions actions = new AppActions();
        List<Boolean> values = new ArrayList<>();

        actions.setTrayEnabled(false);
        actions.bindTray(values::add);
        actions.setTrayEnabled(false);
        actions.setTrayEnabled(true);

        assertEquals(List.of(false, true), values);
    }

    @Test
    void myAppsProfileHooksAreBoundIndependently() {
        AppActions actions = new AppActions();
        AtomicInteger exports = new AtomicInteger();
        AtomicInteger imports = new AtomicInteger();
        actions.bindMyAppsProfile(exports::incrementAndGet, imports::incrementAndGet);

        actions.exportMyApps();
        actions.importMyApps();

        assertEquals(1, exports.get());
        assertEquals(1, imports.get());

        actions.bindMyAppsProfile(null, null);
        actions.exportMyApps();
        actions.importMyApps();
        assertEquals(1, exports.get());
        assertEquals(1, imports.get());
    }
}
