package com.drfits.ports.portsgui;

import com.drfits.ports.portsgui.core.OsPlatform;
import com.drfits.ports.portsgui.ui.AppStylesheet;
import com.drfits.ports.portsgui.ui.AwtAboutHandler;
import com.drfits.ports.portsgui.ui.AwtPreferencesHandler;
import com.drfits.ports.portsgui.ui.AwtReopenHandler;
import com.drfits.ports.portsgui.ui.WindowBounds;
import com.drfits.ports.portsgui.ui.dock.AwtDockIcon;
import com.drfits.ports.portsgui.ui.dock.DockIcon;
import com.drfits.ports.portsgui.ui.dock.DockPolicy;
import com.drfits.ports.portsgui.ui.tray.TrayManager;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.event.EventHandler;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.image.Image;
import javafx.stage.Stage;
import javafx.stage.WindowEvent;

import java.io.IOException;
import java.net.URL;
import java.util.Objects;
import java.util.function.BooleanSupplier;

/**
 * Application entry point. Keeps only lifecycle wiring: build the context,
 * apply the theme, load the shell, show the window, hand the tray its actions, close
 * resources.
 */
public final class PortsGuiApplication extends Application {

    public static final String TITLE = "Ports GUI";
    private static final String MAIN_VIEW = "/com/drfits/ports/portsgui/ui/main-view.fxml";
    private static final String[] ICONS = {"icons/app-icon.png", "icons/app-icon-256.png"};

    private AppContext context;
    private TrayManager tray;
    private DockPolicy dockPolicy = DockPolicy.noop();
    private WindowBounds lastBounds;

    public PortsGuiApplication() {
        // Required by the JavaFX launcher.
    }

    @Override
    public void init() {
        // Launcher thread, before the FX toolkit starts: the only file read at startup.
        context = AppContext.system();
    }

    @Override
    public void start(Stage stage) throws IOException {
        if (context == null) {
            context = AppContext.system();
        }
        context.themeManager().applyInitial();
        Parent root = context.loadView(MAIN_VIEW);
        Scene scene = new Scene(root, 1080, 720);
        AppStylesheet.install(scene);

        stage.setTitle(TITLE);
        stage.setMinWidth(560);
        stage.setMinHeight(560);
        stage.setScene(scene);
        installIcons(stage);
        // Closing the window hides it; the tray keeps the app alive.
        Platform.setImplicitExit(false);
        // macOS: the first AWT use must happen on this (main) thread. Warm it up before the
        // tray thread runs; concurrent first use deadlocks and the window never paints.
        TrayManager.warmUpAwt();
        // The activation-policy bridge is native, so it is opened once, after AWT is warm.
        dockPolicy = DockPolicy.system(context.paths().platform());
        tray = context.settingsService().trayEnabled()
                ? TrayManager.system(context.state(), context.actions(), context.i18n())
                : null;
        // The Settings switch applies live: install or remove the icon without a restart.
        context.actions().bindTray(enabled -> applyTrayEnabled(stage, enabled));
        // Both settings are read at close time: either switch off exits on the next close.
        stage.setOnCloseRequest(closeRequestHandler(this::backgroundAllowed,
                () -> hideToTray(stage), this::quit));
        stage.show();
        // A second app launch reaches this window instead of opening another one.
        SingleInstance instance = SingleInstance.current();
        if (instance != null) {
            instance.onActivate(() -> reopen(stage));
        }
        // Minimising to the Dock releases the same state as closing to the tray; both routes
        // rebuild lazily on return.
        stage.iconifiedProperty().addListener((observable, wasIconified, iconified) -> {
            if (context == null) {
                return;
            }
            if (iconified) {
                context.windowHidden();
            } else if (stage.isShowing()) {
                context.windowShown();
            }
        });
        // AWT is warm now, so the tray executor and the Dock icon cannot race its init.
        if (tray != null) {
            tray.install(() -> reopen(stage), this::quit);
        }
        installDockIcon();
        // macOS: the application menu's About and Settings items open the in-app surfaces, and a
        // Dock click reopens the window. The callbacks arrive off the FX thread, so they are
        // marshalled before touching any node.
        if (context.paths().platform() == OsPlatform.MAC) {
            AwtAboutHandler.install(() -> Platform.runLater(context.actions()::about));
            AwtPreferencesHandler.install(() -> Platform.runLater(context.actions()::settings));
            AwtReopenHandler.install(() -> Platform.runLater(() -> reopen(stage)));
        }
    }

    @Override
    public void stop() {
        TrayManager current = tray;
        tray = null;
        if (current != null) {
            current.close();
        }
        DockPolicy policy = dockPolicy;
        dockPolicy = DockPolicy.noop();
        policy.close();
        if (context != null) {
            context.close();
            context = null;
        }
        SingleInstance instance = SingleInstance.current();
        if (instance != null) {
            instance.close();
        }
    }

    /**
     * Hides with a live tray, quits without one. Always consumes: the app owns the exit. The tray
     * check runs at event time so a settings change applies to the next close.
     */
    static EventHandler<WindowEvent> closeRequestHandler(BooleanSupplier background,
                                                        Runnable hide, Runnable quit) {
        Objects.requireNonNull(background, "background");
        Objects.requireNonNull(hide, "hide");
        Objects.requireNonNull(quit, "quit");
        return event -> {
            event.consume();
            if (background.getAsBoolean()) {
                hide.run();
            } else {
                quit.run();
            }
        };
    }

    /** A tray that can open the window again keeps the process alive on close. */
    private boolean backgroundAllowed() {
        TrayManager current = tray;
        return keepInBackground(current != null && current.isActive(),
                context != null && context.settingsService().trayEnabled(),
                context != null && context.settingsService().closeToTray());
    }

    /** Closing quits unless the menu bar can bring the window back and the user asked for it. */
    static boolean keepInBackground(boolean trayActive, boolean trayEnabled,
                                    boolean closeToTray) {
        return trayActive && trayEnabled && closeToTray;
    }

    /**
     * Applies the menu-bar switch on the FX thread. Disabling removes the icon but keeps the
     * manager idle; enabling reinstalls it. The app still quits on close while disabled because
     * {@link #backgroundAllowed()} reads the persisted setting.
     */
    private void applyTrayEnabled(Stage stage, boolean enabled) {
        if (context == null) {
            return;
        }
        TrayManager current = tray;
        if (!enabled) {
            if (current != null) {
                current.uninstall();
            }
            return;
        }
        if (current != null && current.isActive()) {
            return;
        }
        if (current == null) {
            current = TrayManager.system(context.state(), context.actions(), context.i18n());
            tray = current;
        }
        current.install(() -> reopen(stage), this::quit);
    }

    /** Close-to-menu-bar: remember the geometry, release the UI state, hide, drop the Dock icon. */
    private void hideToTray(Stage stage) {
        lastBounds = WindowBounds.of(stage);
        if (context != null) {
            context.windowHidden();
        }
        stage.hide();
        dockPolicy.accessory();
    }

    /** Tray or Dock: restore the Dock policy and the last geometry, rebuild the UI, then focus. */
    private void reopen(Stage stage) {
        dockPolicy.regular();
        WindowBounds bounds = lastBounds;
        // One-shot: a later Dock click must not drag a visible window back to stale geometry.
        lastBounds = null;
        if (bounds != null) {
            bounds.applyTo(stage);
        }
        if (!stage.isShowing()) {
            stage.show();
        }
        if (stage.isIconified()) {
            stage.setIconified(false);
        }
        // An accessory app orders a restored window behind the active app until the process is
        // activated; toFront alone only raises it inside our own process.
        dockPolicy.activate();
        stage.toFront();
        stage.requestFocus();
        if (context != null) {
            context.windowShown();
        }
    }

    /**
     * macOS only, last in {@link #start}: the AWT Dock API may initialise AWT, so it never runs
     * before the first paint and its failures stay non-fatal.
     */
    private void installDockIcon() {
        DockIcon.install(context.paths().platform() == OsPlatform.MAC,
                AwtDockIcon::supported,
                () -> PortsGuiApplication.class.getResource(DockIcon.ICON_RESOURCE),
                AwtDockIcon::install);
    }

    private static void installIcons(Stage stage) {
        for (String resource : ICONS) {
            URL url = PortsGuiApplication.class.getResource(resource);
            if (url != null) {
                stage.getIcons().add(new Image(url.toExternalForm(), 0, 0, true, true));
            }
        }
    }

    private void quit() {
        TrayManager current = tray;
        tray = null;
        if (current != null) {
            current.close();
        }
        Platform.exit();
    }
}
