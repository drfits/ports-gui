package com.drfits.ports.portsgui;

import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.control.CheckBox;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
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
import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** AC1–AC7: the Search route owns the window toolbar and one plain meta row. */
@ExtendWith(ApplicationExtension.class)
class SearchToolbarTest {

    private Path home;
    private AppContext context;
    private FakePortsGateway gateway;
    private Stage stage;

    @Start
    void start(Stage stage) throws IOException {
        this.stage = stage;
        home = Files.createTempDirectory("ports-gui-search-toolbar");
        gateway = FakePortsGateway.standard();
        context = UiTestSupport.show(stage, home, UiTestSupport.MAIN_VIEW, gateway);
    }

    @AfterEach
    void tearDown() {
        context.close();
        UiTestSupport.deleteRecursively(home);
    }

    @Test
    void searchRouteOwnsTheTitleAndDropsInContentIdentity() throws Exception {
        openSearch();

        assertEquals("Search", stage.getTitle());
        for (String gone : List.of("#titleLabel", "#subtitleLabel", "#offlineLabel",
                "#bundledPill", "#zeroCliPill")) {
            assertNull(node(gone), gone + " is gone from the content");
        }

        runOnFx(context.actions()::navigateInstalled);
        UiTestSupport.awaitFx(() -> "Installed".equals(stage.getTitle()));
        assertEquals("Installed", stage.getTitle());
    }

    @Test
    void queryFieldRendersInTheShellToolbarWithoutTheChip() throws Exception {
        openSearch();

        HBox slot = (HBox) lookup("#toolbarSlot");
        assertEquals(List.of("searchToolbar"), UiTestSupport.onFx(() -> slot.getChildren().stream()
                .map(Node::getId).toList()));
        assertNotNull(lookup("#searchEditor"), "the shared SearchField renders in the toolbar");
        TextField input = (TextField) lookup("#queryField");
        assertEquals("Search ports, descriptions or categories…",
                UiTestSupport.onFx(input::getPromptText));
        assertNotNull(lookup("#searchEditor").lookup(".search-icon"));
        assertNull(lookup("#searchEditor").lookup(".shortcut-chip"));
        assertNull(node("#shortcutSlot"));
    }

    @Test
    void clearAndEscapeEmptyTheFieldWithoutOverlappingTextAt820(FxRobot robot) throws Exception {
        openSearch();
        robot.interact(() -> stage.setWidth(820));
        UiTestSupport.awaitFx(() -> stage.getWidth() >= 819);

        TextField input = (TextField) lookup("#queryField");
        robot.interact(() -> input.setText("ffmpeg"));
        Node clear = UiTestSupport.onFx(() -> lookup("#searchEditor").lookup(".search-clear"));
        UiTestSupport.awaitFx(clear::isVisible);
        Bounds clearBounds = UiTestSupport.onFx(
                () -> clear.localToScene(clear.getBoundsInLocal()));
        Bounds fieldBounds = UiTestSupport.onFx(
                () -> lookup("#searchEditor").localToScene(
                        lookup("#searchEditor").getBoundsInLocal()));
        assertTrue(clearBounds.getMaxX() <= fieldBounds.getMaxX(),
                "clear never overlaps the field edge or the query text");

        robot.interact(((javafx.scene.control.Button) clear)::fire);
        assertEquals("", UiTestSupport.onFx(input::getText));
        assertTrue(UiTestSupport.onFx(input::isFocused), "clear refocuses the field");

        robot.interact(() -> input.setText("git"));
        UiTestSupport.awaitFx(clear::isVisible);
        robot.interact(() -> input.fireEvent(new javafx.scene.input.KeyEvent(
                javafx.scene.input.KeyEvent.KEY_PRESSED, "", "",
                javafx.scene.input.KeyCode.ESCAPE, false, false, false, false)));
        assertEquals("", UiTestSupport.onFx(input::getText));
    }

    @Test
    void enteringSearchFocusesAndSelectsTheQuery(FxRobot robot) throws Exception {
        openSearch();
        TextField input = (TextField) lookup("#queryField");
        robot.interact(() -> input.setText("git"));

        runOnFx(context.actions()::navigateInstalled);
        UiTestSupport.awaitFx(() -> node("#portsToolbar") != null);
        openSearch();

        UiTestSupport.awaitFx(input::isFocused);
        assertEquals("git", UiTestSupport.onFx(input::getSelectedText));

        runOnFx(context.actions()::shellFocusSearch);
        UiTestSupport.awaitFx(input::isFocused);
        assertEquals("git", UiTestSupport.onFx(input::getSelectedText));
        assertTrue(UiTestSupport.onFx(input::isFocused));
    }

    @Test
    void oneCategoryPopUpMovedIntoTheMetaRowLeftOfTheLibraryToggle() throws Exception {
        openSearch();

        Node toolbar = lookup("#searchToolbar");
        assertTrue(UiTestSupport.onFx(() -> toolbar.lookupAll(".menu-button").isEmpty()),
                "the toolbar holds only the query field");
        MenuButton category = (MenuButton) lookup("#categoryFilter");
        assertEquals("All categories", UiTestSupport.onFx(category::getText));
        assertEquals(List.of("All categories", "Developer & CLI", "Media & Graphics",
                        "Network & Internet", "System & Archives"),
                UiTestSupport.onFx(() -> category.getItems().stream()
                        .map(MenuItem::getText).toList()));
        assertNull(node("#categoryLabel"), "no second fixed scope bar");

        Node meta = lookup("#searchMeta");
        assertTrue(UiTestSupport.onFx(() -> meta.lookup("#categoryFilter") != null),
                "the category pop-up lives in the meta row");
        Bounds categoryBounds = UiTestSupport.onFx(
                () -> category.localToScene(category.getBoundsInLocal()));
        Bounds toggleBounds = UiTestSupport.onFx(() -> {
            Node hide = node("#hideLibraryCheck");
            return hide.localToScene(hide.getBoundsInLocal());
        });
        assertTrue(categoryBounds.getMaxX() <= toggleBounds.getMinX(),
                "the pop-up sits immediately left of Hide library subports");
        assertEquals(toggleBounds.getMinY(), categoryBounds.getMinY(), 12.0,
                "both share the filter row baseline");
    }

    @Test
    void queryFieldKeepsTheInstalledFilterPositionAndWidth(FxRobot robot) throws Exception {
        robot.interact(() -> stage.setWidth(1280));
        UiTestSupport.awaitFx(() -> stage.getWidth() >= 1279);
        runOnFx(context.actions()::navigateInstalled);
        UiTestSupport.awaitFx(() -> node("#filterSearch") != null);
        Bounds installed = UiTestSupport.onFx(() -> {
            Node field = node("#filterSearch");
            return field.localToScene(field.getBoundsInLocal());
        });

        openSearch();
        Bounds query = UiTestSupport.onFx(() -> {
            Node field = node("#searchEditor");
            return field.localToScene(field.getBoundsInLocal());
        });

        assertEquals(installed.getMinX(), query.getMinX(), 0.5,
                "the query field never jumps horizontally between routes");
        assertEquals(installed.getWidth(), query.getWidth(), 0.5,
                "both routes share one field width");
    }

    @Test
    void libraryToggleLivesInTheMetaRow() throws Exception {
        openSearch();

        CheckBox hide = (CheckBox) lookup("#hideLibraryCheck");
        assertTrue(UiTestSupport.onFx(hide::isSelected), "checked by default");
        Node row = UiTestSupport.onFx(() -> hide.getParent().getParent());
        assertEquals("searchMeta", UiTestSupport.onFx(row::getId),
                "the toggle keeps the meta row as its filter row");
        assertNull(UiTestSupport.onFx(() -> lookup("#searchToolbar").lookup("#hideLibraryCheck")));
    }

    @Test
    void busySpinnerKeepsToolbarControlsInPlace(FxRobot robot) throws Exception {
        openSearch();
        CompletableFuture<List<com.drfits.ports.portsgui.core.PortSearchHit>> pending =
                gateway.queueSearchAnswer();
        TextField input = (TextField) lookup("#queryField");
        Node category = lookup("#categoryFilter");
        Node field = lookup("#searchEditor");
        double categoryX = UiTestSupport.onFx(
                () -> category.localToScene(category.getBoundsInLocal()).getMinX());
        double fieldX = UiTestSupport.onFx(
                () -> field.localToScene(field.getBoundsInLocal()).getMinX());

        robot.interact(() -> input.setText("zl"));
        WaitForAsyncUtils.waitFor(5, java.util.concurrent.TimeUnit.SECONDS,
                () -> gateway.searchCalls() == 1);
        Node busy = lookup("#searchBusy");
        UiTestSupport.awaitFx(busy::isVisible);
        assertEquals(categoryX, UiTestSupport.onFx(
                () -> category.localToScene(category.getBoundsInLocal()).getMinX()), 0.5);
        assertEquals(fieldX, UiTestSupport.onFx(
                () -> field.localToScene(field.getBoundsInLocal()).getMinX()), 0.5);

        pending.complete(List.of(new com.drfits.ports.portsgui.core.PortSearchHit(
                "zlib", "1.3.1", List.of("archivers"), "zlib library")));
        UiTestSupport.awaitFx(() -> !busy.isVisible());
        assertEquals(categoryX, UiTestSupport.onFx(
                () -> category.localToScene(category.getBoundsInLocal()).getMinX()), 0.5);
        assertEquals(fieldX, UiTestSupport.onFx(
                () -> field.localToScene(field.getBoundsInLocal()).getMinX()), 0.5);
    }

    private void openSearch() {
        runOnFx(context.actions()::navigateSearch);
        awaitNode("#searchToolbar");
        awaitNode("#queryField");
    }

    private static void runOnFx(Runnable action) {
        WaitForAsyncUtils.waitForAsyncFx(1000, () -> {
            action.run();
            return null;
        });
    }

    private void awaitNode(String selector) {
        try {
            UiTestSupport.awaitNode(stage, selector);
        } catch (Exception error) {
            throw new AssertionError(error);
        }
    }

    private Node node(String selector) {
        return UiTestSupport.node(stage, selector);
    }

    private Node lookup(String selector) {
        Node node = node(selector);
        assertNotNull(node, selector);
        return node;
    }
}
