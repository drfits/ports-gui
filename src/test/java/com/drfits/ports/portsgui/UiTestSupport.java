package com.drfits.ports.portsgui;

import com.drfits.ports.portsgui.backend.DiskUsagePort;
import com.drfits.ports.portsgui.backend.EnvironmentSnapshotPort;
import com.drfits.ports.portsgui.backend.PortsGateway;
import com.drfits.ports.portsgui.backend.UrlOpener;
import com.drfits.ports.portsgui.config.AppPaths;
import com.drfits.ports.portsgui.core.InstallDateResolver;
import com.drfits.ports.portsgui.core.OsPlatform;
import com.drfits.ports.portsgui.ui.AppStylesheet;
import com.drfits.ports.portsgui.ui.components.ModalHost;
import com.drfits.ports.portsgui.ui.operation.OperationSheet;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;
import org.testfx.api.FxRobot;
import org.testfx.util.WaitForAsyncUtils;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import java.util.stream.Stream;

/** Shared setup for the few headless UI tests: temp config dir, fake gateway. */
final class UiTestSupport {

    /** Shared wait budget for the UI tests. */
    static final long TIMEOUT_SECONDS = 5;
    static final String MAIN_VIEW = "/com/drfits/ports/portsgui/ui/main-view.fxml";
    static final String PORTS_VIEW = "/com/drfits/ports/portsgui/ui/ports/ports-view.fxml";
    static final String SEARCH_VIEW = "/com/drfits/ports/portsgui/ui/search/search-view.fxml";
    static final String STYLESHEET = "/com/drfits/ports/portsgui/styles/app.css";

    private UiTestSupport() {
    }

    static AppContext show(Stage stage, Path home, String view) {
        return show(stage, home, view, FakePortsGateway.standard(), FakeDiskUsagePort.standard());
    }

    static AppContext show(Stage stage, Path home, String view, PortsGateway gateway) {
        return show(stage, home, view, gateway, FakeDiskUsagePort.standard());
    }

    static AppContext show(Stage stage, Path home, String view, PortsGateway gateway,
                           DiskUsagePort diskUsage) {
        return show(stage, home, view, gateway, diskUsage, null);
    }

    static AppContext show(Stage stage, Path home, String view, PortsGateway gateway,
                           DiskUsagePort diskUsage, UrlOpener urlOpener) {
        return show(stage, home, view, gateway, diskUsage, urlOpener, Locale.ENGLISH);
    }

    /** Test seam: an explicit initial locale, independent of the host and restored by callers. */
    static AppContext show(Stage stage, Path home, String view, PortsGateway gateway,
                           DiskUsagePort diskUsage, UrlOpener urlOpener, Locale locale) {
        return show(stage, home, view, gateway, diskUsage, urlOpener, locale, null);
    }

    /** Test seam: an explicit locale and date resolver keep UI date tests off the real tree. */
    static AppContext show(Stage stage, Path home, String view, PortsGateway gateway,
                           DiskUsagePort diskUsage, UrlOpener urlOpener, Locale locale,
                           InstallDateResolver installDates) {
        return show(stage, home, view, gateway, diskUsage, urlOpener, locale, installDates, null);
    }

    /** Test seam: an explicit environment port keeps the Guard card off the real machine. */
    static AppContext show(Stage stage, Path home, String view, PortsGateway gateway,
                           EnvironmentSnapshotPort environmentSnapshots) {
        return show(stage, home, view, gateway, FakeDiskUsagePort.standard(), null,
                Locale.ENGLISH, null, environmentSnapshots);
    }

    /** Full test seam: explicit locale, date resolver and environment port. */
    static AppContext show(Stage stage, Path home, String view, PortsGateway gateway,
                           DiskUsagePort diskUsage, UrlOpener urlOpener, Locale locale,
                           InstallDateResolver installDates,
                           EnvironmentSnapshotPort environmentSnapshots) {
        AppContext context = new AppContext(
                new AppPaths(OsPlatform.MAC, Map.of(), home), gateway, diskUsage, urlOpener,
                locale, installDates, null, environmentSnapshots);
        context.themeManager().applyInitial();
        Parent root = context.loadView(view);
        if (!MAIN_VIEW.equals(view)) {
            // Single-view fixtures get the same overlays the shell mounts, so modal and progress
            // flows stay real.
            ModalHost host = new ModalHost();
            context.state().modals().attach(host);
            StackPane operationLayer = new StackPane();
            operationLayer.setId("operationLayer");
            operationLayer.setPickOnBounds(false);
            OperationSheet sheet = new OperationSheet(operationLayer, context.i18n(),
                    context.state().operation(), context.settingsService()::autoCloseProgress);
            context.state().operations().attach(sheet);
            root = new StackPane(root, operationLayer, host);
        }
        Scene scene = new Scene(root, 1000, 660);
        scene.getStylesheets().add(stylesheet());
        stage.setScene(scene);
        // TestFX reuses one Stage across classes; a previous resize must not leak into this one.
        stage.setWidth(1000);
        stage.setHeight(660);
        stage.show();
        return context;
    }

    /**
     * Replaces the running context on the FX thread and returns the new one. Callers must then
     * gate on a signal owned by the new context before looking nodes up: the old scene's nodes
     * can satisfy shared selectors, and the ports view is loaded on a deferred pulse.
     */
    static AppContext swap(FxRobot robot, Stage stage, AppContext previous, Path home, String view,
                           PortsGateway gateway, DiskUsagePort diskUsage) {
        AppContext[] next = new AppContext[1];
        robot.interact(() -> {
            previous.close();
            next[0] = show(stage, home, view, gateway, diskUsage);
        });
        return next[0];
    }

    /** Waits until the current scene graph (not a stale window) exposes the node and pumps FX. */
    static void awaitNode(Stage stage, String selector) throws Exception {
        awaitFx(() -> node(stage, selector) != null);
        WaitForAsyncUtils.waitForFxEvents();
    }

    /**
     * Reads JavaFX-owned state on the FX thread. {@code WaitForAsyncUtils.waitFor} evaluates its
     * condition on the test thread, where a control's items, a scene-graph traversal or a render
     * that updates several nodes in one pulse can be observed half-applied. Reading an
     * {@code ObservableList} there also races with {@code setAll} (ConcurrentModificationException).
     */
    static <T> T onFx(Callable<T> read) {
        return WaitForAsyncUtils.waitForAsyncFx(TimeUnit.SECONDS.toMillis(TIMEOUT_SECONDS), read);
    }

    /** Waits for a condition evaluated on the FX thread, never on the test thread. */
    static void awaitFx(BooleanSupplier condition) throws Exception {
        WaitForAsyncUtils.waitFor(TIMEOUT_SECONDS, TimeUnit.SECONDS,
                () -> onFx(condition::getAsBoolean));
    }

    /** Current scene's node, looked up on the FX thread; {@code null} when absent. */
    static Node node(Stage stage, String selector) {
        return onFx(() -> {
            Scene scene = stage.getScene();
            return scene == null || scene.getRoot() == null
                    ? null : scene.getRoot().lookup(selector);
        });
    }

    /** Label text read on the FX thread; {@code null} when the label is absent. */
    static String text(Stage stage, String selector) {
        return onFx(() -> node(stage, selector) instanceof Label label ? label.getText() : null);
    }

    static String stylesheet() {
        return AppStylesheet.url();
    }

    static Node syncConsent(FxRobot robot) {
        return robot.lookup("#syncConsentModal").tryQuery().orElse(null);
    }

    /** The toolbar's accent Update All button (#109), after the view is mounted. */
    static Button updateAllButton(FxRobot robot) {
        return robot.lookup("#updateAllButton").queryAs(Button.class);
    }

    /**
     * Opens the Update All confirmation (#109) and confirms it, either keeping the historical
     * upgrade chain or selecting the download-only path. Waits for the card to mount and close.
     */
    static void confirmUpdateAll(FxRobot robot, boolean downloadOnly) throws Exception {
        Platform.runLater(() -> updateAllButton(robot).fire());
        WaitForAsyncUtils.waitFor(TIMEOUT_SECONDS, TimeUnit.SECONDS,
                () -> onFx(() -> updateAllModal(robot) != null
                        && updateAllModal(robot).lookup("#updateAllConfirm") != null
                        && updateAllModal(robot).lookup("#updateAllDownloadOnly") != null));
        Node modal = updateAllModal(robot);
        if (downloadOnly) {
            CheckBox box = (CheckBox) modal.lookup("#updateAllDownloadOnly");
            Platform.runLater(() -> box.setSelected(true));
            WaitForAsyncUtils.waitFor(TIMEOUT_SECONDS, TimeUnit.SECONDS,
                    () -> onFx(box::isSelected));
        }
        Platform.runLater(() -> ((Button) modal.lookup("#updateAllConfirm")).fire());
        WaitForAsyncUtils.waitFor(TIMEOUT_SECONDS, TimeUnit.SECONDS,
                () -> updateAllModal(robot) == null);
        // The removal happens before the shell's onClose callback on the same pulse; let that
        // callback (which starts the command) finish before the caller asserts on the operation.
        WaitForAsyncUtils.waitForFxEvents();
    }

    private static Node updateAllModal(FxRobot robot) {
        return robot.lookup("#updateAllModal").tryQuery().orElse(null);
    }

    /** Waits for the #9 consent modal and confirms the run; the caller triggered it asynchronously. */
    static void confirmSyncConsent(FxRobot robot) throws Exception {
        WaitForAsyncUtils.waitFor(TIMEOUT_SECONDS, TimeUnit.SECONDS,
                () -> onFx(() -> syncConsent(robot) != null
                        && syncConsent(robot).lookup("#syncConsentRun") != null));
        Node modal = syncConsent(robot);
        javafx.application.Platform.runLater(
                () -> ((Button) modal.lookup("#syncConsentRun")).fire());
        WaitForAsyncUtils.waitFor(TIMEOUT_SECONDS, TimeUnit.SECONDS,
                () -> syncConsent(robot) == null);
    }

    static void deleteRecursively(Path root) {
        if (root == null || !Files.exists(root)) {
            return;
        }
        try (Stream<Path> paths = Files.walk(root)) {
            paths.sorted(Comparator.reverseOrder()).forEach(path -> {
                try {
                    Files.deleteIfExists(path);
                } catch (IOException ignored) {
                    // best effort cleanup
                }
            });
        } catch (IOException ignored) {
            // best effort cleanup
        }
    }
}
