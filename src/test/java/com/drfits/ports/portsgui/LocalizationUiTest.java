package com.drfits.ports.portsgui;

import com.drfits.ports.portsgui.backend.DiskUsagePort;
import com.drfits.ports.portsgui.backend.PortsGateway;
import com.drfits.ports.portsgui.config.AppPaths;
import com.drfits.ports.portsgui.core.OsPlatform;
import com.drfits.ports.portsgui.core.LocaleCatalog;
import com.drfits.ports.portsgui.ui.MainController;
import com.drfits.ports.portsgui.ui.Typography;
import javafx.application.Platform;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBase;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TableView;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.Tooltip;
import javafx.scene.control.skin.TableColumnHeader;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.testfx.api.FxRobot;
import org.testfx.framework.junit5.ApplicationExtension;
import org.testfx.framework.junit5.Start;
import org.testfx.util.WaitForAsyncUtils;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Runtime language switching: selector, first paint, preservation, About, dialogs, layout. */
@ExtendWith(ApplicationExtension.class)
class LocalizationUiTest {

    private static final List<String> ACTION_IDS = List.of(
            "#checkUpdatesButton", "#cleanButton", "#updateAllButton");

    private Path home;
    private Stage stage;
    private AppContext context;
    private FakePortsGateway gateway;
    private Locale defaultLocale;

    @Start
    void start(Stage stage) throws IOException {
        this.stage = stage;
        this.defaultLocale = Locale.getDefault();
        home = Files.createTempDirectory("ports-gui-i18n");
        gateway = FakePortsGateway.standard();
        context = UiTestSupport.show(stage, home, UiTestSupport.MAIN_VIEW, gateway,
                FakeDiskUsagePort.standard());
    }

    @AfterEach
    void tearDown() {
        Locale.setDefault(defaultLocale);
        context.close();
        UiTestSupport.deleteRecursively(home);
    }

    @Test
    void languageAndDiagnosticsAreNoLongerInTheStatusBar(FxRobot robot) throws Exception {
        restart(robot, FakePortsGateway.missing(), FakeDiskUsagePort.unavailable(),
                Locale.ENGLISH);
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> robot.lookup("#emptyStateTitle").queryAs(Label.class).getText()
                        .equals("MacPorts is not available"));

        assertTrue(robot.lookup("#languageSelector").tryQuery().isEmpty());
        assertTrue(robot.lookup("#languageGlobe").tryQuery().isEmpty());
        assertTrue(robot.lookup("#statusInfoButton").tryQuery().isEmpty());
        assertTrue(robot.lookup("#prefixLabel").queryAs(Label.class).isVisible());
        assertEquals("–", robot.lookup("#prefixLabel").queryAs(Label.class).getText());
    }

    @Test
    void germanDefaultLocalePaintsGermanBeforeTheFirstRefresh(FxRobot robot) throws Exception {
        restart(robot, FakePortsGateway.standard(), FakeDiskUsagePort.standard(), Locale.GERMAN);

        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () ->
                robot.lookup("#portsButton").queryAs(Button.class).getText()
                        .equals("Installiert"));
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () ->
                "Installiert".equals(stage.getTitle()));

        assertEquals("Installiert", robot.lookup("#portsButton").queryAs(Button.class).getText());
        assertEquals("Installiert", stage.getTitle());
        assertEquals(Locale.GERMAN, context.i18n().localeValue());
        assertEquals(defaultLocale, Locale.getDefault(), "the app must not change the JVM default");
    }

    @Test
    void germanSystemLocalePaintsGermanWithoutAnInjectedLocale(FxRobot robot) throws Exception {
        Locale previous = Locale.getDefault();
        Locale.setDefault(Locale.GERMANY);
        try {
            AppContext[] next = new AppContext[1];
            Scene[] scene = new Scene[1];
            String[] navText = new String[1];
            robot.interact(() -> {
                context.close();
                next[0] = new AppContext(new AppPaths(OsPlatform.MAC, Map.of(), home), gateway);
                next[0].themeManager().applyInitial();
                Parent root = next[0].loadView(UiTestSupport.MAIN_VIEW);
                scene[0] = new Scene(root, 1000, 660);
                scene[0].getStylesheets().add(UiTestSupport.stylesheet());
                navText[0] = ((Button) scene[0].getRoot().lookup("#portsButton")).getText();
            });
            context = next[0];

            assertEquals("Installiert", navText[0],
                    "the production context must follow the JVM locale before any paint");
            assertEquals(Locale.GERMAN, context.i18n().localeValue());

            robot.interact(() -> {
                stage.setScene(scene[0]);
                stage.show();
            });
            WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () ->
                    robot.lookup("#portsButton").queryAs(Button.class).getText()
                            .equals("Installiert"));
            assertEquals(Locale.GERMANY, Locale.getDefault(),
                    "the app must not change the JVM default");
        } finally {
            Locale.setDefault(previous);
        }
    }

    @Test
    void switchingToGermanChangesChromeAndEnglishRestoresIt(FxRobot robot) throws Exception {
        awaitRows(robot, 2);
        selectByName(robot, "zlib");
        awaitInspector(robot, "Active");
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () ->
                robot.lookup("#inspectorDescription").queryAs(Label.class).getText()
                        .contains("lossless"));
        int callsBefore = gateway.totalCallCount();

        robot.interact(() -> context.i18n().setLocale(Locale.GERMAN));

        awaitText(robot, "#portsButton", "Installiert");
        UiTestSupport.awaitFx(() -> "Installiert".equals(stage.getTitle()));
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () ->
                robot.lookup("#filterField").queryAs(TextField.class).getPromptText()
                        .equals("Installierte Ports filtern"));
        awaitText(robot, "#inspectorStatusBadge", "Aktiv");
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () ->
                robot.lookup("#lastRefreshLabel").queryAs(Label.class).getText()
                        .startsWith("Zuletzt aktualisiert"));
        TableView<?> columnsTable = robot.lookup("#portsTable").queryAs(TableView.class);
        assertEquals("Installiert", columnsTable.getColumns().get(2).getText());
        assertEquals("Version", columnsTable.getColumns().get(1).getText());
        assertTrue(robot.lookup("#inspectorDescription").queryAs(Label.class).getText()
                .contains("lossless"), "raw CLI description stays untranslated");
        assertEquals(callsBefore, gateway.totalCallCount(),
                "a language switch must not call the gateway");

        robot.interact(() -> context.i18n().setLocale(Locale.ENGLISH));

        awaitText(robot, "#portsButton", "Installed");
        UiTestSupport.awaitFx(() -> "Installed".equals(stage.getTitle()));
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () ->
                robot.lookup("#filterField").queryAs(TextField.class).getPromptText()
                        .equals("Filter installed ports"));
        awaitText(robot, "#inspectorStatusBadge", "Active");
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () ->
                robot.lookup("#lastRefreshLabel").queryAs(Label.class).getText()
                        .startsWith("Last refreshed"));
        assertEquals("Installed", columnsTable.getColumns().get(2).getText());
        assertEquals(callsBefore, gateway.totalCallCount());

        String status = robot.lookup("#lastRefreshLabel").queryAs(Label.class).getText();
        int sameLocaleCalls = gateway.totalCallCount();
        robot.interact(() -> context.i18n().setLocale(Locale.ENGLISH));
        WaitForAsyncUtils.waitForFxEvents();
        assertEquals(status, robot.lookup("#lastRefreshLabel").queryAs(Label.class).getText());
        assertEquals(sameLocaleCalls, gateway.totalCallCount());
    }

    @Test
    void filterLabelsAndTooltipsFollowTheLocale(FxRobot robot) throws Exception {
        awaitRows(robot, 2);
        CheckBox requested = robot.lookup("#requestedOnlyCheck").queryAs(CheckBox.class);
        CheckBox active = robot.lookup("#activeOnlyCheck").queryAs(CheckBox.class);

        assertEquals("Hide dependencies", requested.getText());
        assertEquals("Hide old builds", active.getText());
        assertEquals("Hide automatic library dependencies and show only programs you installed "
                + "yourself. Uncheck to show dependencies again.",
                requested.getTooltip().getText());
        assertEquals("Hide old builds kept on disk for rollback and show only the versions in use. "
                + "Uncheck to inspect old builds again.", active.getTooltip().getText());

        int callsBefore = gateway.totalCallCount();
        robot.interact(() -> context.i18n().setLocale(Locale.forLanguageTag("ru")));
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> requested.getText().equals("Скрыть зависимости"));

        assertEquals("Скрыть старые сборки", active.getText());
        assertEquals("Скрывает автоматически установленные библиотеки-зависимости и оставляет "
                + "только программы, которые вы установили сами. Снимите галочку, чтобы показать "
                + "зависимости снова.", requested.getTooltip().getText());
        assertEquals("Скрывает старые неактивные сборки, которые остаются на диске для отката, "
                        + "и показывает только используемые версии. Снимите галочку, чтобы увидеть "
                        + "их снова.", active.getTooltip().getText());
        assertEquals(callsBefore, gateway.totalCallCount(),
                "a language switch must not call the gateway");

        Parent settings = UiTestSupport.onFx(
                () -> context.loadView(MainController.SETTINGS_VIEW));
        robot.interact(() -> stage.getScene().setRoot(settings));
        robot.interact(() -> context.i18n().setLocale(Locale.ENGLISH));
        awaitText(robot, "#sectionUpdatesTitle", "Updates");
        robot.interact(() -> context.i18n().setLocale(Locale.GERMAN));
        awaitText(robot, "#sectionUpdatesTitle", "Aktualisierungen");
        assertEquals("Nachdem ein Befehl mit 0 endet.",
                robot.lookup("#autoCloseSwitchDescription").queryAs(Label.class).getText());
    }

    @Test
    void switchPreservesFilterCheckboxesSelectionAndInspectorScroll(FxRobot robot) throws Exception {
        awaitRows(robot, 2);
        CheckBox activeOnly = robot.lookup("#activeOnlyCheck").queryAs(CheckBox.class);
        CheckBox requestedOnly = robot.lookup("#requestedOnlyCheck").queryAs(CheckBox.class);
        robot.interact(() -> {
            activeOnly.setSelected(false);
            requestedOnly.setSelected(false);
        });
        awaitRows(robot, 3);
        TextField filter = robot.lookup("#filterField").queryAs(TextField.class);
        robot.interact(() -> filter.setText("zlib"));
        awaitRows(robot, 1);
        selectByName(robot, "zlib");
        awaitInspector(robot, "Active");
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () ->
                robot.lookup("#inspectorDescription").queryAs(Label.class).getText()
                        .contains("lossless"));

        ScrollPane inspectorScroll = robot.lookup("#inspectorScroll")
                .queryAs(ScrollPane.class);
        robot.interact(() -> {
            inspectorScroll.applyCss();
            inspectorScroll.layout();
            inspectorScroll.setVvalue(1);
        });
        WaitForAsyncUtils.waitForFxEvents();
        int callsBefore = gateway.totalCallCount();

        robot.interact(() -> context.i18n().setLocale(Locale.GERMAN));
        awaitText(robot, "#portsButton", "Installiert");
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> inspectorScroll.getVvalue() > 0.5);

        assertEquals("zlib", filter.getText());
        assertFalse(activeOnly.isSelected());
        assertFalse(requestedOnly.isSelected());
        TableView<?> table = robot.lookup("#portsTable").queryAs(TableView.class);
        assertEquals(1, table.getItems().size());
        assertEquals("zlib", ((com.drfits.ports.portsgui.ui.ports.PortRow)
                table.getSelectionModel().getSelectedItem()).name());
        assertTrue(inspectorScroll.isVisible());
        assertEquals("zlib", robot.lookup("#inspectorName").queryAs(Label.class).getText());
        assertTrue(inspectorScroll.getVvalue() > 0.5,
                "the inspector scroll position survives the switch");
        assertEquals(callsBefore, gateway.totalCallCount());
    }

    @Test
    void aboutFollowsTheLanguageLiveAndOnReopen(FxRobot robot) throws Exception {
        robot.interact(() -> context.actions().about());
        Node about = awaitAbout();
        assertEquals("About Ports GUI", about.getAccessibleText());

        robot.interact(() -> context.i18n().setLocale(Locale.GERMAN));
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () ->
                "Über Ports GUI".equals(about.getAccessibleText()));
        assertTrue(text(about, "#aboutNote")
                .startsWith("Ports GUI liest MacPorts nur"));
        assertTrue(rowText(about, "#aboutMacPorts").contains("/opt/local"));
        assertTrue(text(about, "#aboutVersion").startsWith("Version "));
        assertEquals("Quellcode und Releases auf GitHub", text(about, "#aboutLink"));

        robot.clickOn("#aboutClose");
        awaitNoAbout();
        robot.interact(() -> context.actions().about());
        Node reopened = awaitAbout();
        assertEquals("Über Ports GUI", reopened.getAccessibleText());

        robot.interact(() -> context.i18n().setLocale(Locale.ENGLISH));
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () ->
                "About Ports GUI".equals(reopened.getAccessibleText()));
        assertEquals("Close", text(reopened, "#aboutClose"));
    }

    @Test
    void confirmationAfterASwitchUsesLocalizedChromeAndButtons(FxRobot robot) throws Exception {
        restart(robot, FakePortsGateway.standard(), FakeDiskUsagePort.standard(), Locale.GERMAN);
        Button clean = awaitEnabledClean(robot);

        robot.interact(() -> Platform.runLater(clean::fire));
        Node modal = awaitCleanModal(robot);
        String subtitle = ((Label) modal.lookup("#cleanModalSubtitle")).getText();
        assertTrue(subtitle.startsWith("Inaktive Builds"), subtitle);
        Button reclaim = (Button) modal.lookup("#cleanReclaim");
        Button cancel = (Button) modal.lookup("#cleanCancel");
        assertNotNull(reclaim);
        assertNotNull(cancel);
        assertEquals("3.40 GB freigeben", reclaim.getText());
        assertEquals("Abbrechen", cancel.getText());
        robot.interact(cancel::fire);
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> cleanModal(robot) == null);
        assertEquals(defaultLocale, Locale.getDefault());
    }

    @Test
    void inFlightRefreshReportsInTheNewLanguage(FxRobot robot) throws Exception {
        restart(robot, FakePortsGateway.gated(), FakeDiskUsagePort.standard(), Locale.ENGLISH);
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> robot.lookup("#busyIndicator").queryAs(ProgressIndicator.class).isVisible());

        robot.interact(() -> context.i18n().setLocale(Locale.GERMAN));
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> robot.lookup("#busyIndicator").queryAs(ProgressIndicator.class).isVisible());

        gateway.releaseInstalled();
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () ->
                robot.lookup("#lastRefreshLabel").queryAs(Label.class).getText()
                        .startsWith("Zuletzt aktualisiert"));
        assertFalse(context.state().loading().get());
    }

    @Test
    void operationFinishingAfterASwitchUsesOnlyTheNewLanguage(FxRobot robot) throws Exception {
        awaitRows(robot, 2);
        gateway.gatePrivileged();
        gateway.privilegedExitsWith(1);
        gateway.privilegedOutput("Error: boom");
        UiTestSupport.confirmUpdateAll(robot, false);
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> robot.lookup("#operationStatus").tryQuery().isPresent());
        assertEquals("Running MacPorts operation…",
                robot.lookup("#operationStatus").queryAs(Label.class).getText());

        robot.interact(() -> context.i18n().setLocale(Locale.GERMAN));
        robot.interact(gateway::releasePrivileged);

        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> {
            Label badge = robot.lookup("#operationBadge").tryQuery()
                    .map(node -> (Label) node)
                    .orElse(null);
            return badge != null && badge.getText().contains("Fehlgeschlagen");
        });
        assertTrue(robot.lookup("#operationProgress").tryQuery().isPresent(),
                "the finished sheet stays open");
        Label status = robot.lookup("#operationStatus").queryAs(Label.class);
        assertTrue(status.getText().contains("Error: boom"), status.getText());
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> {
            javafx.scene.Node toast = robot.lookup("#toast-operation-result").tryQuery()
                    .orElse(null);
            return toast != null
                    && toast.getAccessibleText().contains("Alle Ports aktualisieren fehlgeschlagen");
        });
        String toastText = robot.lookup("#toast-operation-result").query()
                .getAccessibleText();
        assertTrue(toastText.contains("Error: boom"), toastText);
        assertFalse(toastText.contains("failed"), toastText);
        assertFalse(toastText.contains("Update all ports"), toastText);
    }

    @Test
    void variantHintsChangeWithTheLanguage(FxRobot robot) throws Exception {
        awaitRows(robot, 2);
        selectByName(robot, "zlib");
        awaitInspector(robot, "Active");
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> !hints(robot).isEmpty());
        String english = hints(robot).get(0);
        assertTrue(english.contains("universal binary"), english);

        robot.interact(() -> context.i18n().setLocale(Locale.GERMAN));

        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> hints(robot).stream()
                .anyMatch(text -> text.contains("Universal-Binärdatei")));
        assertNotEquals(english, hints(robot).get(0));
    }

    @Test
    void everyLocaleFitsAtTheMinimumWindowSize(FxRobot robot) throws Exception {
        awaitRows(robot, 2);
        selectByName(robot, "zlib");
        awaitInspector(robot, "Active");

        for (Locale locale : LocaleCatalog.SUPPORTED) {
            assertFits(robot, locale);
        }
    }

    @Test
    void everyLocalePaintsTechnicalDataInTheMonoFamily(FxRobot robot) throws Exception {
        awaitRows(robot, 2);
        String mono = UiTestSupport.onFx(Typography.families()::mono);

        for (Locale locale : LocaleCatalog.SUPPORTED) {
            robot.interact(() -> {
                context.i18n().setLocale(locale);
                Parent root = stage.getScene().getRoot();
                root.applyCss();
                root.layout();
            });
            String family = UiTestSupport.onFx(() -> {
                Label version = (Label) stage.getScene().getRoot().lookup("#sidebarVersionLabel");
                return version == null ? null : version.getFont().getFamily();
            });
            assertEquals(mono, family, locale + ": sidebar version uses the mono family");
        }
    }

    private void assertFits(FxRobot robot, Locale locale) {
        robot.interact(() -> {
            context.i18n().setLocale(locale);
            stage.setWidth(820);
            stage.setHeight(560);
        });
        robot.interact(() -> {
            Parent root = stage.getScene().getRoot();
            // Locale text and font metrics settle on the first pass; the geometry that depends on
            // them lands on the next one, as it does on the next pulse in the running app.
            for (int pass = 0; pass < 2; pass++) {
                root.applyCss();
                root.layout();
            }
        });

        Label installed = robot.lookup("#installedLabel").queryAs(Label.class);
        Label prefix = robot.lookup("#prefixLabel").queryAs(Label.class);
        assertTrue(installed.isVisible(), locale + ": metrics visible");
        assertTrue(prefix.isVisible(), locale + ": prefix visible");
        assertTrue(installed.localToScene(installed.getBoundsInLocal()).getMaxX()
                        <= robot.lookup("#statusBar").queryAs(HBox.class)
                        .localToScene(robot.lookup("#statusBar").queryAs(HBox.class)
                                .getBoundsInLocal()).getMaxX() + 0.5,
                locale + ": footer metrics stay inside the bar");

        FlowPane toolbar = robot.lookup("#portsToolbar").queryAs(FlowPane.class);
        for (String id : ACTION_IDS) {
            ButtonBase button = robot.lookup(id).queryAs(ButtonBase.class);
            assertTrue(button.isVisible(), locale + ": " + id + " must stay visible");
            assertTrue(button.getWidth() > 0, locale + ": " + id + " must keep a width");
        }
        Bounds toolbarBounds = toolbar.localToScene(toolbar.getBoundsInLocal());
        for (Node child : toolbar.getChildren()) {
            if (!child.isVisible() || child.prefHeight(-1) <= 0) {
                continue;
            }
            Bounds bounds = child.localToScene(child.getBoundsInLocal());
            assertTrue(bounds.getWidth() > 0,
                    locale + ": toolbar child " + child.getId() + " must keep a width");
            assertTrue(bounds.getMinX() >= toolbarBounds.getMinX() - 0.5,
                    locale + ": toolbar child " + child.getId() + " starts inside the toolbar");
            assertTrue(bounds.getMaxX() <= toolbarBounds.getMaxX() + 0.5,
                    locale + ": toolbar child " + child.getId() + " must not be clipped: "
                            + bounds + " vs " + toolbarBounds);
            assertTrue(bounds.getMaxY() <= toolbarBounds.getMaxY() + 0.5,
                    locale + ": toolbar child " + child.getId()
                            + " stays inside the toolbar height");
        }
        ScrollPane inspectorScroll = robot.lookup("#inspectorScroll")
                .queryAs(ScrollPane.class);
        assertEquals(javafx.scene.control.ScrollPane.ScrollBarPolicy.NEVER,
                inspectorScroll.getHbarPolicy());
        assertMetadataAndInspectorTextFit(robot, locale);
        assertEquals(context.i18n().t("sidebar.masterDetailTitle"),
                robot.lookup("#masterDetailTitle").queryAs(Label.class).getText(),
                locale + ": sidebar hint title must follow the locale");
        assertEquals(context.i18n().t("sidebar.masterDetailBody"),
                robot.lookup("#masterDetailBody").queryAs(Label.class).getText(),
                locale + ": sidebar hint body must follow the locale");

        for (String id : List.of("#requestedOnlyCheck", "#activeOnlyCheck")) {
            CheckBox box = robot.lookup(id).queryAs(CheckBox.class);
            assertFalse(box.getText().isBlank(), locale + ": " + id + " has no text");
            assertTrue(box.getWidth() + 0.5 >= box.prefWidth(-1),
                    locale + ": " + id + " clips its label (width=" + box.getWidth()
                            + ", pref=" + box.prefWidth(-1) + ")");
        }

        assertMigrationBannerFits(robot, locale);
        assertInspectorSectionsFit(robot, locale);

        robot.interact(() -> {
            stage.setWidth(1000);
            stage.setHeight(660);
        });
    }

    private void assertMetadataAndInspectorTextFit(FxRobot robot, Locale locale) {
        for (Node node : robot.lookup(".meta-caption").queryAll()) {
            Label label = (Label) node;
            assertTrue(label.getWidth() + 0.5 >= label.prefWidth(-1),
                    locale + ": metadata caption clipped: " + label.getText());
        }
        for (Node node : robot.lookup(".variant-name").queryAll()) {
            Label label = (Label) node;
            assertTrue(label.isWrapText() || label.getWidth() + 0.5 >= label.prefWidth(-1),
                    locale + ": variant name clipped: " + label.getText());
            assertNotNull(label.getTooltip(), locale + ": variant name has no full-text tooltip");
        }
        for (Node node : robot.lookup(".source-build").queryAll()) {
            Label label = (Label) node;
            assertTrue(label.getWidth() + 0.5 >= label.prefWidth(-1),
                    locale + ": Source build tag clipped");
        }
        Hyperlink docs = robot.lookup("#inspectorDocs").tryQuery()
                .filter(Hyperlink.class::isInstance).map(Hyperlink.class::cast).orElse(null);
        if (docs != null && docs.isVisible()) {
            assertTrue(docs.getWidth() + 0.5 >= docs.prefWidth(-1),
                    locale + ": Documentation link clipped: " + docs.getText());
        }
        TableView<?> table = robot.lookup("#portsTable").queryAs(TableView.class);
        TableColumn<?, ?> installed = table.getColumns().get(2);
        TableColumnHeader header = robot.lookup(".column-header").queryAll().stream()
                .filter(TableColumnHeader.class::isInstance)
                .map(TableColumnHeader.class::cast)
                .filter(candidate -> candidate.getTableColumn() == installed)
                .findFirst().orElse(null);
        assertNotNull(header, locale + ": Installed header missing");
        Tooltip tooltip = (Tooltip) header.getProperties().get(Tooltip.class.getName());
        assertNotNull(tooltip, locale + ": Installed header has no full-text tooltip");
        assertEquals(installed.getText(), tooltip.getText(),
                locale + ": header tooltip carries the full localized label");
    }

    private void assertMigrationBannerFits(FxRobot robot, Locale locale) {
        robot.interact(() -> context.state().markMigrationRequired("", false));
        robot.interact(() -> {
            Parent root = stage.getScene().getRoot();
            root.applyCss();
            root.layout();
        });

        Label title = robot.lookup("#migrationTitleLabel").queryAs(Label.class);
        Label reason = robot.lookup("#migrationReasonLabel").queryAs(Label.class);
        assertFalse(title.getText().isBlank(), locale + ": migration title is blank");
        assertEquals(context.i18n().t("migration.defaultReason"), reason.getText(),
                locale + ": the banner shows the localized default reason");
        assertTrue(reason.getHeight() + 0.5 >= reason.prefHeight(reason.getWidth()),
                locale + ": migration reason clips");
        assertTrue(title.getWidth() > 0 && reason.getWidth() > 0,
                locale + ": migration banner collapsed");

        robot.interact(() -> context.state().clearMigration());
        robot.interact(() -> {
            Parent root = stage.getScene().getRoot();
            root.applyCss();
            root.layout();
        });
    }

    private void assertInspectorSectionsFit(FxRobot robot, Locale locale) {
        List<Node> titles = List.copyOf(robot.lookup(".inspector-section-title").queryAll());
        assertFalse(titles.isEmpty(), locale + ": inspector section titles missing");
        for (Node node : titles) {
            Label label = (Label) node;
            assertFalse(label.getText().isBlank(), locale + ": blank inspector section");
            assertTrue(label.getWidth() + 0.5 >= label.prefWidth(-1),
                    locale + ": inspector section clipped: " + label.getText()
                            + " width " + label.getWidth() + " pref " + label.prefWidth(-1));
        }
    }

    private static List<String> hints(FxRobot robot) {
        return robot.lookup(".variant-hint").queryAllAs(Label.class).stream()
                .map(Label::getText)
                .toList();
    }

    private void restart(FxRobot robot, PortsGateway next, DiskUsagePort diskUsage,
                         Locale locale) {
        robot.interact(() -> {
            context.close();
            context = UiTestSupport.show(stage, home, UiTestSupport.MAIN_VIEW, next, diskUsage,
                    null, locale);
            if (next instanceof FakePortsGateway fake) {
                gateway = fake;
            }
        });
        WaitForAsyncUtils.waitForFxEvents();
        try {
            UiTestSupport.awaitNode(stage, "#portsButton");
        } catch (Exception failure) {
            throw new AssertionError("main view did not load", failure);
        }
    }

    private static void awaitText(FxRobot robot, String selector, String expected)
            throws Exception {
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () ->
                robot.lookup(selector).queryAs(javafx.scene.control.Labeled.class)
                        .getText().equals(expected));
    }

    private void awaitRows(FxRobot robot, int expected) throws Exception {
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> {
            TableView<?> table = robot.lookup("#portsTable").tryQuery()
                    .map(node -> (TableView<?>) node)
                    .orElse(null);
            return table != null && table.getItems().size() == expected;
        });
    }

    private static void selectByName(FxRobot robot, String name) {
        TableView<?> table = robot.lookup("#portsTable").queryAs(TableView.class);
        robot.interact(() -> {
            for (int i = 0; i < table.getItems().size(); i++) {
                if (table.getItems().get(i) instanceof
                        com.drfits.ports.portsgui.ui.ports.PortRow row
                        && row.name().equals(name)) {
                    table.getSelectionModel().select(i);
                    return;
                }
            }
            throw new AssertionError("no row for " + name);
        });
    }

    private static void awaitInspector(FxRobot robot, String badge) throws Exception {
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () ->
                robot.lookup("#inspectorStatusBadge").tryQuery()
                        .map(node -> ((Label) node).getText().equals(badge))
                        .orElse(false));
    }

    private Button awaitEnabledClean(FxRobot robot) throws Exception {
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> {
            Button clean = robot.lookup("#cleanButton").tryQuery()
                    .map(node -> (Button) node)
                    .orElse(null);
            return clean != null && !clean.isDisabled()
                    && clean.getText().startsWith("Speicher freigeben");
        });
        return robot.lookup("#cleanButton").queryAs(Button.class);
    }

    private static Node awaitCleanModal(FxRobot robot) throws Exception {
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> cleanModal(robot) != null);
        return cleanModal(robot);
    }

    private static Node cleanModal(FxRobot robot) {
        return robot.lookup("#cleanModal").tryQuery().orElse(null);
    }

    private static Node awaitAbout() throws Exception {
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> aboutNode() != null);
        return aboutNode();
    }

    private static void awaitNoAbout() throws Exception {
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> aboutNode() == null);
    }

    private static Node aboutNode() {
        return sceneNode("#aboutShell");
    }

    private static Node sceneNode(String selector) {
        for (Window window : Window.getWindows()) {
            if (window.isShowing() && window.getScene() != null
                    && window.getScene().getRoot() != null) {
                Node found = window.getScene().getRoot().lookup(selector);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private static String text(Node root, String selector) {
        javafx.scene.control.Labeled label =
                (javafx.scene.control.Labeled) root.lookup(selector);
        assertNotNull(label, selector);
        return label.getText();
    }

    /** Concatenates a fact cell's visible label segments in layout order. */
    private static String rowText(Node root, String selector) {
        Node cell = root.lookup(selector);
        assertNotNull(cell, selector);
        StringBuilder text = new StringBuilder();
        if (cell instanceof javafx.scene.Parent parent) {
            for (Node child : parent.getChildrenUnmodifiable()) {
                if (child instanceof javafx.scene.control.Label label && label.isVisible()) {
                    text.append(label.getText());
                }
            }
        }
        return text.toString();
    }
}
