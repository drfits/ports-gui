package com.drfits.ports.portsgui;

import com.drfits.ports.portsgui.core.InstallDateResolver;
import com.drfits.ports.portsgui.core.InstallDateText;
import com.drfits.ports.portsgui.core.PortEntry;
import com.drfits.ports.portsgui.ui.ports.PortRow;
import javafx.scene.Node;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.Labeled;
import javafx.scene.control.TableView;
import javafx.stage.Stage;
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
import java.nio.file.attribute.FileTime;
import java.time.Instant;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Locale-formatted installation dates in the Installed table, inspector and build rows. */
@ExtendWith(ApplicationExtension.class)
class InstallDateUiTest {

    private static final Instant OLDER = Instant.parse("2024-01-02T10:00:00Z");
    private static final Instant NEWER = Instant.parse("2024-03-04T12:00:00Z");

    private Path home;
    private AppContext context;
    private Stage stage;

    @Start
    void start(Stage stage) throws IOException {
        this.stage = stage;
        home = Files.createTempDirectory("ports-gui-dates");
        Path software = Files.createDirectories(
                home.resolve("var").resolve("macports").resolve("software"));
        archive(software, "aom", "aom-3.15.1_0.tbz2", OLDER);
        archive(software, "aom", "aom-3.15.3_0.tbz2", NEWER);
        // zlib deliberately has no software directory: it must render the unknown value.
        context = UiTestSupport.show(stage, home, UiTestSupport.PORTS_VIEW,
                FakePortsGateway.standard(), FakeDiskUsagePort.standard(), null, Locale.ENGLISH,
                InstallDateResolver.of(software));
    }

    @AfterEach
    void tearDown() {
        context.close();
        UiTestSupport.deleteRecursively(home);
    }

    @Test
    void tableInspectorAndBuildRowsShowLocaleDates(FxRobot robot) throws Exception {
        TableView<PortRow> table = readyTable(robot);
        String older = expected(OLDER, Locale.ENGLISH);
        String newer = expected(NEWER, Locale.ENGLISH);

        await(() -> dateTexts(table).containsAll(Set.of(older, newer)));
        assertTrue(dateTexts(table).contains("Unknown"), "zlib has no archive");

        select(robot, table, "aom", "3.15.3_0");
        await(() -> newer.equals(text("#inspectorInstalledOn")));
        assertEquals(InstallDateText.tooltip(NEWER, Locale.ENGLISH),
                label("#inspectorInstalledOn").getTooltip().getText());

        await(() -> node("#versionDate-3-15-1-0") != null);
        assertEquals(older, text("#versionDate-3-15-1-0"));
        assertEquals(newer, text("#versionDate-3-15-3-0"));

        select(robot, table, "zlib", "1.3.1_0");
        await(() -> "Unknown".equals(text("#inspectorInstalledOn")));
    }

    @Test
    void languageSwitchReformatsDatesWithoutRestart(FxRobot robot) throws Exception {
        TableView<PortRow> table = readyTable(robot);
        select(robot, table, "aom", "3.15.3_0");
        await(() -> expected(NEWER, Locale.ENGLISH).equals(text("#inspectorInstalledOn")));

        String german = expected(NEWER, Locale.GERMAN);
        robot.interact(() -> context.i18n().setLocale(Locale.GERMAN));

        await(() -> dateTexts(table).contains(german));
        await(() -> german.equals(text("#inspectorInstalledOn")));
        assertEquals(expected(OLDER, Locale.GERMAN), text("#versionDate-3-15-1-0"));
    }

    private String expected(Instant at, Locale locale) {
        return InstallDateText.date(at, context.i18n().messages(), locale);
    }

    private TableView<PortRow> readyTable(FxRobot robot) throws Exception {
        UiTestSupport.awaitNode(stage, "#portsTable");
        TableView<PortRow> table = tableView();
        CheckBox activeOnly = (CheckBox) node("#activeOnlyCheck");
        CheckBox requestedOnly = (CheckBox) node("#requestedOnlyCheck");
        Instant before = context.state().refreshedAt().get();
        robot.interact(() -> {
            activeOnly.setSelected(false);
            requestedOnly.setSelected(false);
        });
        await(() -> {
            Instant after = context.state().refreshedAt().get();
            return after != null && !after.equals(before) && table.getItems().size() == 3;
        });
        return table;
    }

    @SuppressWarnings("unchecked")
    private TableView<PortRow> tableView() {
        Node node = node("#portsTable");
        return node instanceof TableView<?> table ? (TableView<PortRow>) table : null;
    }

    private static Set<String> dateTexts(TableView<PortRow> table) {
        Set<String> texts = new HashSet<>();
        for (Node node : table.lookupAll(".installed-date-text")) {
            if (node instanceof Labeled labeled && labeled.getText() != null
                    && !labeled.getText().isBlank()) {
                texts.add(labeled.getText());
            }
        }
        return texts;
    }

    private void select(FxRobot robot, TableView<PortRow> table, String name, String version) {
        robot.interact(() -> {
            for (int i = 0; i < table.getItems().size(); i++) {
                PortEntry entry = table.getItems().get(i).port();
                if (entry.name().equals(name) && entry.version().equals(version)) {
                    table.getSelectionModel().select(i);
                    return;
                }
            }
        });
    }

    private Label label(String selector) {
        Node node = node(selector);
        assertNotNull(node, "missing node " + selector);
        return (Label) node;
    }

    private String text(String selector) {
        Node node = node(selector);
        return node instanceof Labeled labeled ? labeled.getText() : null;
    }

    private Node node(String selector) {
        return stage.getScene() == null ? null : stage.getScene().getRoot().lookup(selector);
    }

    private static void await(Check check) throws Exception {
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, check::ok);
        WaitForAsyncUtils.waitForFxEvents();
    }

    private static void archive(Path software, String port, String fileName, Instant mtime)
            throws IOException {
        Path dir = Files.createDirectories(software.resolve(port));
        Path file = Files.writeString(dir.resolve(fileName), "archive");
        Files.setLastModifiedTime(file, FileTime.from(mtime));
    }

    @FunctionalInterface
    private interface Check {
        boolean ok() throws Exception;
    }
}
