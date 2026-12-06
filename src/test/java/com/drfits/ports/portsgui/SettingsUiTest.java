package com.drfits.ports.portsgui;

import atlantafx.base.controls.ToggleSwitch;
import com.drfits.ports.portsgui.backend.CacheAdminPort;
import com.drfits.ports.portsgui.backend.MacPortsSourcesReader;
import com.drfits.ports.portsgui.config.UpdateCheckMode;
import com.drfits.ports.portsgui.core.MacPortsInstallation;
import com.drfits.ports.portsgui.core.PortExecutables;
import com.drfits.ports.portsgui.ui.AppState;
import com.drfits.ports.portsgui.ui.SettingsController;
import com.drfits.ports.portsgui.ui.components.ModalRelay;
import com.drfits.ports.portsgui.ui.components.ModalShell;
import javafx.event.ActionEvent;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.RadioButton;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.input.KeyCode;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.kordamp.ikonli.feather.Feather;
import org.kordamp.ikonli.javafx.FontIcon;
import org.testfx.api.FxRobot;
import org.testfx.framework.junit5.ApplicationExtension;
import org.testfx.framework.junit5.Start;
import org.testfx.util.WaitForAsyncUtils;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Settings route and the six flat sections from #127; copy lives in SettingsCopyTest. */
@ExtendWith(ApplicationExtension.class)
class SettingsUiTest {

    private static final String SETTINGS_VIEW =
            "/com/drfits/ports/portsgui/ui/settings-view.fxml";

    private Path home;
    private Stage stage;
    private AppContext context;
    private FakePortsGateway gateway;
    private Stage fixtureStage;
    private SettingsController fixtureController;

    @Start
    void start(Stage stage) throws Exception {
        this.stage = stage;
        home = Files.createTempDirectory("ports-gui-settings");
        gateway = FakePortsGateway.standard();
        context = UiTestSupport.show(stage, home, UiTestSupport.MAIN_VIEW, gateway);
        UiTestSupport.awaitNode(stage, "#portsButton");
    }

    @AfterEach
    void tearDown() {
        if (fixtureController != null) {
            fixtureController.close();
        }
        if (fixtureStage != null) {
            fx(fixtureStage::close);
        }
        context.close();
        UiTestSupport.deleteRecursively(home);
    }

    @Test
    void windowTitleIsSettings(FxRobot robot) throws Exception {
        openSettings(robot);
        assertEquals("Settings", stage.getTitle());
    }

    @Test
    void flatSectionsHaveNoHeadingCardsOrFilterSwitches(FxRobot robot) throws Exception {
        openSettings(robot);
        assertTrue(robot.lookup(".screen-title").tryQuery().isEmpty());
        assertTrue(robot.lookup(".screen-subtitle").tryQuery().isEmpty());
        assertTrue(robot.lookup("#shortcutSlot").tryQuery().isEmpty());
        assertEquals("Menu bar", text("#sectionMenuBarTitle"));
        assertTrue(robot.lookup("#filtersCard").tryQuery().isEmpty());
        assertTrue(robot.lookup("#myAppsSwitch").tryQuery().isEmpty());
        assertEquals(0, robot.lookup(".settings-card").queryAll().size());
        assertEquals(0, robot.lookup(".settings-card-icon").queryAll().size());
        assertEquals(7, robot.lookup(".settings-group").queryAll().size());
        Button clearCache = robot.lookup("#cacheClearButton").queryAs(Button.class);
        assertTrue(clearCache.getStyleClass().contains("settings-danger"),
                "cache clearing carries the destructive role, not the neutral Export style");
    }

    @Test
    void clearingTheCacheAsksTheHostToRebuild() throws Exception {
        AtomicInteger clears = new AtomicInteger();
        AtomicInteger rebuilds = new AtomicInteger();
        CacheAdminPort admin = new CacheAdminPort() {
                    @Override
                    public boolean available() {
                        return true;
                    }

                    @Override
                    public long sizeBytes() {
                        return 1024;
                    }

                    @Override
                    public void clear() {
                        clears.incrementAndGet();
                    }

                    @Override
                    public boolean enabled() {
                        return true;
                    }

                    @Override
                    public void setEnabled(boolean enabled) {
                    }
                };
        loadSettingsFixture(MacPortsInstallation.none(), path -> Optional.empty(), admin,
                rebuilds::incrementAndGet);

        AtomicReference<ModalShell> dialog = new java.util.concurrent.atomic.AtomicReference<>();
        ModalRelay.Sink sink = new ModalRelay.Sink() {
                    @Override
                    public boolean show(ModalShell shell) {
                        dialog.set(shell);
                        return true;
                    }

                    @Override
                    public void dismiss() {
                        dialog.set(null);
                    }

                    @Override
                    public boolean showing() {
                        return dialog.get() != null;
                    }
                };
        context.state().modals().attach(sink);
        try {
            Button clear = fixtureLookup("#cacheClearButton");
            fx(clear::fire);
            Button confirm = (Button) dialog.get().lookup("#cacheClearConfirm");
            fx(confirm::fire);
        } finally {
            context.state().modals().detach(sink);
        }

        fixtureAwait(() -> rebuilds.get() == 1);
        assertEquals(1, clears.get(), "the clear runs once, and only then the rebuild");
        assertEquals(context.i18n().t("settings.cache.size",
                        com.drfits.ports.portsgui.core.ByteSizes.formatCompact(1024)),
                fixtureText("#cacheDetail"),
                "the size row refreshes as soon as the clear finishes");
    }

    @Test
    void cacheSwitchPersistsAndReachesTheHostLive() throws Exception {
        java.util.List<Boolean> states = new java.util.concurrent.CopyOnWriteArrayList<>();
        AtomicInteger clears = new AtomicInteger();
        CacheAdminPort admin = new CacheAdminPort() {
            @Override
            public boolean available() {
                return true;
            }

            @Override
            public long sizeBytes() {
                return 1024;
            }

            @Override
            public void clear() {
                clears.incrementAndGet();
            }

            @Override
            public boolean enabled() {
                return true;
            }

            @Override
            public void setEnabled(boolean enabled) {
                states.add(enabled);
            }
        };
        loadSettingsFixture(MacPortsInstallation.none(), path -> Optional.empty(), admin, null);

        ToggleSwitch cacheSwitch = fixtureLookup("#cacheSwitch");
        fx(() -> cacheSwitch.setSelected(false));
        fixtureAwait(() -> !context.settingsService().portCacheEnabled());
        assertEquals(java.util.List.of(false), states, "the cache stops reading at once");
        assertEquals(0, clears.get(), "switching off deletes the database in the cache port");
        fx(() -> cacheSwitch.setSelected(true));
        fixtureAwait(() -> context.settingsService().portCacheEnabled());
        assertEquals(java.util.List.of(false, true), states);
    }

    @Test
    void sectionsInPrototypeOrderAndLocalized(FxRobot robot) throws Exception {
        openSettings(robot);
        assertEquals(List.of("Menu bar", "Updates", "Operation window", "Interface",
                        "MacPorts", "Storage", "My Apps"), sectionTitles(robot));
        // Theme follows the system only (#157): no appearance choice remains in Settings.
        assertTrue(robot.lookup("#appearanceDark").tryQuery().isEmpty());
        robot.interact(() -> context.i18n().setLocale(Locale.GERMAN));
        UiTestSupport.awaitFx(() -> "Menüleiste".equals(text("#sectionMenuBarTitle")));
        assertEquals("Oberfläche", text("#sectionAppearanceLanguageTitle"));
    }

    @Test
    void interfaceSectionKeepsOnlyTheLanguageChoice(FxRobot robot) throws Exception {
        openSettings(robot);
        assertEquals(1, robot.lookup("#appearanceLanguageSection .settings-row")
                .queryAll().size());

        @SuppressWarnings("rawtypes")
        ComboBox choice = robot.lookup("#languageChoice").queryAs(ComboBox.class);
        robot.interact(() -> choice.setValue(Locale.GERMAN));
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> context.settingsService().language().orElse(null) == Locale.GERMAN);
    }

    @Test
    void installedFiltersWriteSettingsOnChange(FxRobot robot) {
        CheckBox myApps = robot.lookup("#requestedOnlyCheck").queryAs(CheckBox.class);
        CheckBox active = robot.lookup("#activeOnlyCheck").queryAs(CheckBox.class);
        robot.interact(() -> myApps.setSelected(false));
        robot.interact(() -> active.setSelected(false));
        assertFalse(context.settingsService().myAppsOnly());
        assertFalse(context.settingsService().currentVersionsOnly());
        robot.interact(() -> myApps.setSelected(true));
        assertTrue(context.settingsService().myAppsOnly());
    }

    @Test
    void menuBarAndAutoCloseSwitchesPersist(FxRobot robot) throws Exception {
        openSettings(robot);
        ToggleSwitch tray = robot.lookup("#traySwitch").queryAs(ToggleSwitch.class);
        ToggleSwitch closeToTray =
                robot.lookup("#closeToTraySwitch").queryAs(ToggleSwitch.class);
        ToggleSwitch autoClose = robot.lookup("#autoCloseSwitch").queryAs(ToggleSwitch.class);
        java.util.List<Boolean> trayCalls = new java.util.ArrayList<>();
        context.actions().bindTray(trayCalls::add);
        assertTrue(tray.isSelected());
        assertFalse(closeToTray.isSelected(), "closing quits by default");
        robot.interact(() -> closeToTray.setSelected(true));
        assertTrue(context.settingsService().closeToTray());
        robot.interact(() -> tray.setSelected(false));
        robot.interact(autoClose::fire);
        assertFalse(context.settingsService().trayEnabled());
        assertTrue(closeToTray.isDisabled(), "no icon means no way back, so the row is moot");
        assertTrue(context.settingsService().autoCloseProgress());
        assertEquals(java.util.List.of(false), trayCalls, "the switch applies without a restart");
    }

    @Test
    void updateRowsShowDefaultPillAndPersistWithoutRunningPort(FxRobot robot) throws Exception {
        openSettings(robot);
        RadioButton sync = robot.lookup("#updateModeSync").queryAs(RadioButton.class);
        RadioButton selfupdate = robot.lookup("#updateModeSelfupdate").queryAs(RadioButton.class);
        assertEquals("port sync", command(sync));
        assertEquals("port selfupdate", command(selfupdate));
        assertNotNull(tag(sync));
        assertNull(tag(selfupdate));
        assertNotNull(sync.getGraphic().lookup(".settings-radio-dot"));
        int before = gateway.totalCallCount();
        robot.interact(selfupdate::fire);
        assertEquals(UpdateCheckMode.SELFUPDATE, context.settingsService().updateCheckMode());
        assertEquals(before, gateway.totalCallCount());
    }

    @Test
    void flatControlsAreKeyboardOperableAndRestoreSelection(FxRobot robot) throws Exception {
        openSettings(robot);
        RadioButton sync = robot.lookup("#updateModeSync").queryAs(RadioButton.class);
        RadioButton selfupdate = robot.lookup("#updateModeSelfupdate").queryAs(RadioButton.class);
        int calls = gateway.totalCallCount();
        robot.interact(sync::requestFocus);
        robot.push(KeyCode.DOWN);
        WaitForAsyncUtils.waitForFxEvents();
        assertTrue(selfupdate.isSelected());
        assertEquals(UpdateCheckMode.SELFUPDATE, context.settingsService().updateCheckMode());
        robot.push(KeyCode.UP);
        WaitForAsyncUtils.waitForFxEvents();
        assertTrue(sync.isSelected());
        robot.interact(selfupdate::requestFocus);
        robot.push(KeyCode.SPACE);
        WaitForAsyncUtils.waitForFxEvents();
        assertTrue(selfupdate.isSelected());
        robot.interact(() -> selfupdate.setSelected(false));
        assertTrue(selfupdate.isSelected());
        assertEquals(UpdateCheckMode.SELFUPDATE, context.settingsService().updateCheckMode());
        assertEquals(calls, gateway.totalCallCount());
    }

    @Test
    void macPortsGroupHasLabelledPathAndThreeFacts(FxRobot robot) throws Exception {
        openSettings(robot);
        assertEquals(3, robot.lookup(".settings-fact-row").queryAll().size());
        assertTrue(robot.lookup("#portDetectedKey").tryQuery().isEmpty());
        assertFalse(text("#portPathFoot").isBlank());
    }

    @Test
    void statusGlyphFollowsValidationAndKeepsStoredOverride(FxRobot robot) throws Exception {
        Path executable = executablePath();
        Path notPort = home.resolve(executable.getFileName().toString().endsWith(".exe")
                ? "not-a-port.exe" : "not-a-port");
        Files.copy(executable, notPort, StandardCopyOption.REPLACE_EXISTING);
        notPort.toFile().setExecutable(true);
        Path plain = Files.createFile(home.resolve("plain-file"));
        plain.toFile().setExecutable(false);
        loadSettingsFixture(MacPortsInstallation.none(),
                path -> path.equals(executable) ? Optional.of("2.12.7") : Optional.empty());

        TextField field = fixtureLookup("#portPathField");
        fx(() -> {
            field.setText(executable.toString());
            field.fireEvent(new ActionEvent());
        });
        fixtureAwait(() -> "MacPorts 2.12.7".equals(fixtureText("#portPathStatus")));
        assertTrue(fixtureStatus("ok", Feather.CHECK_CIRCLE));
        String stored = executable.toString();
        assertEquals(stored, context.settingsService().portPath().orElseThrow());

        assertRejected(field, "relative/port", "Use an absolute path.", stored);
        assertRejected(field, home.resolve("missing-port").toString(), "File not found.", stored);
        assertRejected(field, plain.toString(), "File is not executable.", stored);
        assertRejected(field, notPort.toString(),
                "This file did not answer port -q version.", stored);
    }

    @Test
    void resetClearsOverrideAndBlurOrEnterDoesNotRestoreIt(FxRobot robot) throws Exception {
        Path executable = executablePath();
        context.settingsService().setPortPath(executable.toString());
        loadSettingsFixture(MacPortsInstallation.resolve(Optional.of(executable),
                executable.toString()), path -> Optional.of("2.12.7"));
        fixtureAwait(() -> "MacPorts 2.12.7".equals(fixtureText("#portPathStatus")));
        assertTrue(fixtureStatus("ok", Feather.CHECK_CIRCLE));
        TextField field = fixtureLookup("#portPathField");
        Button reset = fixtureLookup("#portPathReset");
        fx(reset::fire);
        assertTrue(context.settingsService().portPath().isEmpty());
        fx(() -> field.fireEvent(new ActionEvent()));
        assertTrue(context.settingsService().portPath().isEmpty());
        fx(field::requestFocus);
        UiTestSupport.awaitFx(field::isFocused);
        fx(() -> fixtureStage.getScene().getRoot().requestFocus());
        UiTestSupport.awaitFx(() -> !field.isFocused());
        assertTrue(context.settingsService().portPath().isEmpty());
    }

    @Test
    void unavailableInstallationShowsWarningAndUnavailableFacts(FxRobot robot) throws Exception {
        openSettings(robot);
        UiTestSupport.awaitFx(() -> "No port executable detected"
                .equals(text("#portPathStatus"))
                && "Unavailable".equals(text("#portPrefixValue"))
                && "sources.conf not found".equals(text("#portSourcesValue")));
        assertEquals("Unavailable", text("#portIndexValue"));
        Label status = robot.lookup("#portPathStatus").queryAs(Label.class);
        assertTrue(status.getStyleClass().contains("error"));
        assertEquals(Feather.ALERT_TRIANGLE, ((FontIcon) status.getGraphic()).getIconCode());
        assertNotNull(status.getGraphic().getParent());
    }

    @Test
    void sourcesEllipsizeWithFullListInTooltipAndAccessibleText(FxRobot robot) throws Exception {
        Path prefix = home.resolve("fixture-prefix");
        Path bin = prefix.resolve("bin");
        Files.createDirectories(bin);
        Files.createDirectories(prefix.resolve("var").resolve("macports"));
        Files.createDirectories(prefix.resolve("etc").resolve("macports"));
        Path port = Files.createFile(bin.resolve("port"));
        Files.writeString(prefix.resolve("etc").resolve("macports").resolve("sources.conf"),
                "rsync://macports-ports\nhttps://macports-extra\nfile://local-overlay\n");
        loadSettingsFixture(MacPortsInstallation.resolve(Optional.of(port), ""),
                path -> Optional.of("2.12.7"));

        fixtureAwait(() -> {
            String value = fixtureText("#portSourcesValue");
            return value != null && value.contains("(+2 more)");
        });
        Label sources = fixtureLookup("#portSourcesValue");
        assertEquals("rsync://macports-ports (+2 more)", sources.getText());
        Tooltip tooltip = sources.getTooltip();
        assertNotNull(tooltip);
        assertEquals("rsync://macports-ports\nhttps://macports-extra\nfile://local-overlay",
                tooltip.getText());
        assertEquals(tooltip.getText(), sources.getAccessibleText());
    }

    @Test
    void myAppsRowReflectsCountEmptyAndUnknownWithoutBadge(FxRobot robot) throws Exception {
        openSettings(robot);
        int[] calls = new int[2];
        context.actions().bindMyAppsProfile(() -> calls[0]++, () -> calls[1]++);
        robot.interact(() -> context.state().requestedTotal().set(13));
        assertFalse(text("#myAppsLabel").isBlank());
        assertTrue(robot.lookup("#myAppsCountBadge").tryQuery().isEmpty());
        Button export = robot.lookup("#myAppsExportButton").queryAs(Button.class);
        Button importList = robot.lookup("#myAppsImportButton").queryAs(Button.class);
        robot.interact(export::fire);
        robot.interact(importList::fire);
        assertEquals(1, calls[0]);
        assertEquals(1, calls[1]);
        robot.interact(() -> context.state().requestedTotal().set(0));
        assertFalse(text("#myAppsLabel").isBlank());
        assertFalse(text("#myAppsSub").isBlank());
        assertTrue(robot.lookup("#myAppsEmptyLabel").tryQuery().isEmpty());
        robot.interact(() -> context.state().requestedTotal().set(AppState.UNKNOWN_TOTAL));
        assertFalse(robot.lookup("#myAppsLabel").queryAs(Label.class).isVisible());
    }

    @Test
    void chooseButtonsAreTextOnlyAndCancelChangesNothing(FxRobot robot) throws Exception {
        openSettings(robot);
        Button choose = robot.lookup("#portPathChoose").queryAs(Button.class);
        Button reset = robot.lookup("#portPathReset").queryAs(Button.class);
        assertNull(choose.getGraphic());
        assertNull(reset.getGraphic());
        String stored = context.settingsService().portPath().orElse("");
        robot.interact(choose::fire);
        assertEquals(stored, context.settingsService().portPath().orElse(""));
    }

    @Test
    void everyPreferenceSurvivesAViewRebuild(FxRobot robot) throws Exception {
        openSettings(robot);
        ToggleSwitch tray = robot.lookup("#traySwitch").queryAs(ToggleSwitch.class);
        ToggleSwitch autoClose = robot.lookup("#autoCloseSwitch").queryAs(ToggleSwitch.class);
        RadioButton selfupdate = robot.lookup("#updateModeSelfupdate").queryAs(RadioButton.class);
        robot.interact(() -> {
            tray.setSelected(false);
            autoClose.setSelected(true);
            selfupdate.fire();
        });
        UiTestSupport.onFx(() -> context.loadView(SETTINGS_VIEW));
        assertFalse(context.settingsService().trayEnabled());
        assertTrue(context.settingsService().autoCloseProgress());
        assertEquals(UpdateCheckMode.SELFUPDATE, context.settingsService().updateCheckMode());
    }

    private static void fx(Runnable action) {
        UiTestSupport.onFx(() -> {
            action.run();
            return null;
        });
    }

    private void openSettings(FxRobot robot) throws Exception {
        robot.clickOn("#settingsButton");
        UiTestSupport.awaitNode(stage, "#settingsScreen");
    }

    private String text(String selector) {
        return UiTestSupport.text(stage, selector);
    }

    private static List<String> sectionTitles(FxRobot robot) {
        return List.of("#sectionMenuBarTitle", "#sectionUpdatesTitle", "#sectionOperationTitle",
                        "#sectionAppearanceLanguageTitle", "#sectionMacPortsTitle",
                        "#sectionStorageTitle", "#sectionMyAppsTitle").stream()
                .map(id -> robot.lookup(id).queryAs(Label.class).getText())
                .toList();
    }

    private static String command(RadioButton row) {
        return ((Label) row.getGraphic().lookup(".settings-row-label-mono")).getText();
    }

    private static String tag(RadioButton row) {
        Label tag = (Label) row.getGraphic().lookup(".settings-tag");
        return tag == null ? null : tag.getText();
    }

    private void loadSettingsFixture(MacPortsInstallation installation,
                                     PortExecutables.VersionProbe probe) {
        loadSettingsFixture(installation, probe, null, null);
    }

    private void loadSettingsFixture(MacPortsInstallation installation,
                                     PortExecutables.VersionProbe probe,
                                     CacheAdminPort cacheAdmin, Runnable onCacheCleared) {
        UiTestSupport.onFx(() -> {
            try {
                FXMLLoader loader = new FXMLLoader(getClass().getResource(SETTINGS_VIEW));
                loader.setControllerFactory(type -> fixtureController = new SettingsController(
                        context.settingsService(), context.i18n(),
                        context.state(), context.actions(), installation, Runnable::run, probe,
                        new MacPortsSourcesReader(), cacheAdmin, onCacheCleared));
                Parent root = loader.load();
                Scene scene = new Scene(root, 1000, 760);
                scene.getStylesheets().add(UiTestSupport.stylesheet());
                fixtureStage = new Stage();
                fixtureStage.setScene(scene);
                fixtureStage.show();
                return null;
            } catch (Exception failure) {
                throw new IllegalStateException(failure);
            }
        });
    }

    private void assertRejected(TextField field, String input, String sentence, String stored)
            throws Exception {
        fx(() -> {
            field.setText(input);
            field.fireEvent(new ActionEvent());
        });
        fixtureAwait(() -> sentence.equals(fixtureText("#portPathStatus")));
        assertTrue(fixtureStatus("error", Feather.ALERT_TRIANGLE));
        assertEquals(stored, context.settingsService().portPath().orElseThrow());
    }

    private static Path executablePath() {
        Path bin = Path.of(System.getProperty("java.home"), "bin");
        Path java = bin.resolve("java");
        return Files.isExecutable(java) ? java : bin.resolve("java.exe");
    }

    @SuppressWarnings("unchecked")
    private <T> T fixtureLookup(String selector) {
        return (T) UiTestSupport.onFx(
                () -> fixtureStage.getScene().getRoot().lookup(selector));
    }

    private String fixtureText(String selector) {
        return UiTestSupport.onFx(() -> {
            Label label = (Label) fixtureStage.getScene().getRoot().lookup(selector);
            return label == null ? null : label.getText();
        });
    }

    private boolean fixtureStatus(String styleClass, Feather glyph) {
        return UiTestSupport.onFx(() -> {
            Label status = (Label) fixtureStage.getScene().getRoot().lookup("#portPathStatus");
            FontIcon icon = (FontIcon) status.getGraphic();
            return status.getStyleClass().contains(styleClass)
                    && glyph.equals(icon.getIconCode()) && icon.getParent() != null;
        });
    }

    private void fixtureAwait(java.util.function.BooleanSupplier condition) throws Exception {
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> UiTestSupport.onFx(condition::getAsBoolean));
    }
}
