package com.drfits.ports.portsgui;

import com.drfits.ports.portsgui.ui.ports.PortRow;
import javafx.scene.control.MenuBar;
import javafx.scene.control.MenuItem;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.skin.TableColumnHeader;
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
import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;

@ExtendWith(ApplicationExtension.class)
class PortsTableOrderUiTest {

    private Path home;
    private AppContext context;

    @Start
    void start(Stage stage) throws IOException {
        home = Files.createTempDirectory("ports-gui-order");
        context = UiTestSupport.show(stage, home, UiTestSupport.MAIN_VIEW);
    }

    @AfterEach
    void tearDown() {
        context.close();
        UiTestSupport.deleteRecursively(home);
    }

    @Test
    void viewMenuRestoresTheDefaultOrderAndKeepsSortAcrossFiltering(FxRobot robot) throws Exception {
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> context.state().refreshedAt().get() != null);
        TableView<?> table = robot.lookup("#portsTable").queryAs(TableView.class);
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> table.getItems().size() >= 2);
        robot.interact(() -> context.state().activeOnly().set(false));
        UiTestSupport.awaitFx(() -> table.getItems().size() == 3);
        WaitForAsyncUtils.waitForFxEvents();

        TableColumn<?, ?> port = table.getColumns().get(0);
        robot.clickOn(header(robot, port));
        UiTestSupport.awaitFx(() -> port.getSortType() == TableColumn.SortType.ASCENDING
                && !table.getSortOrder().isEmpty());
        assertEquals("aom", first(table));

        robot.clickOn(header(robot, port));
        UiTestSupport.awaitFx(() -> port.getSortType() == TableColumn.SortType.DESCENDING);
        assertEquals("zlib", first(table));

        robot.interact(() -> context.state().filter().set("zzz"));
        UiTestSupport.awaitFx(() -> table.getItems().isEmpty());
        robot.interact(() -> context.state().filter().set(""));
        UiTestSupport.awaitFx(() -> table.getItems().size() == 3);
        assertEquals("zlib", first(table), "filtering must not reset the chosen order");

        robot.interact(() -> menuItem(robot, "menuRestoreOrder").fire());
        UiTestSupport.awaitFx(() -> table.getSortOrder().isEmpty());
        assertEquals(names(context.state().ports()), names(table));
        assertEquals("zlib", first(table));
        var arrow = header(robot, port).lookup(".arrow");
        UiTestSupport.awaitFx(() -> arrow == null || !arrow.isVisible());
    }

    private static List<String> names(TableView<?> table) {
        return UiTestSupport.onFx(() -> table.getItems().stream()
                .filter(PortRow.class::isInstance)
                .map(PortRow.class::cast)
                .map(PortRow::name)
                .toList());
    }

    private static List<String> names(List<PortRow> rows) {
        return rows.stream().map(PortRow::name).toList();
    }

    private static String first(TableView<?> table) {
        return UiTestSupport.onFx(() -> ((PortRow) table.getItems().get(0)).name());
    }

    private static TableColumnHeader header(FxRobot robot, TableColumn<?, ?> column) {
        return robot.lookup(".column-header").queryAll().stream()
                .filter(TableColumnHeader.class::isInstance)
                .map(TableColumnHeader.class::cast)
                .filter(candidate -> candidate.getTableColumn() == column)
                .findFirst()
                .orElseThrow();
    }

    private static MenuItem menuItem(FxRobot robot, String id) {
        MenuBar bar = robot.lookup("#menuBar").queryAs(MenuBar.class);
        return bar.getMenus().stream()
                .flatMap(menu -> menu.getItems().stream())
                .filter(item -> id.equals(item.getId()))
                .findFirst()
                .orElseThrow();
    }
}
