package com.drfits.ports.portsgui;

import com.drfits.ports.portsgui.backend.UrlOpener;
import com.drfits.ports.portsgui.core.CategoryBrowse;
import com.drfits.ports.portsgui.core.PortEntry;
import com.drfits.ports.portsgui.core.MacPortsStatus;
import com.drfits.ports.portsgui.core.PortSearchHit;
import com.drfits.ports.portsgui.ui.ports.PortRow;
import javafx.css.PseudoClass;
import javafx.scene.control.TableRow;
import javafx.scene.layout.Border;
import javafx.scene.layout.BorderStroke;
import javafx.scene.paint.Color;
import javafx.geometry.Bounds;
import javafx.scene.control.ScrollPane;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.GridPane;
import javafx.scene.text.Text;
import javafx.scene.text.TextFlow;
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
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Headless TestFX coverage of the Search route: catalog, debounce, filters, states and copy. */
@ExtendWith(ApplicationExtension.class)
class SearchViewTest {

    private Path home;
    private AppContext context;
    private FakePortsGateway gateway;
    private Stage stage;
    private TextField queryField;
    private TableView<PortSearchHit> results;

    @Start
    @SuppressWarnings("unchecked")
    void start(Stage stage) throws IOException {
        this.stage = stage;
        home = Files.createTempDirectory("ports-gui-search");
        gateway = FakePortsGateway.standard().withGenericDetails();
        context = UiTestSupport.show(stage, home, UiTestSupport.SEARCH_VIEW, gateway,
                FakeDiskUsagePort.standard(), new RecordingUrlOpener());
        stage.setWidth(1000);
        stage.setHeight(660);
        queryField = (TextField) stage.getScene().getRoot().lookup("#queryField");
        results = (TableView<PortSearchHit>) stage.getScene().getRoot().lookup("#resultsTable");
    }

    @AfterEach
    void tearDown() {
        context.close();
        UiTestSupport.deleteRecursively(home);
    }

    @Test
    void resultMetaShowsCountTermAndHiddenOnlyWhenTrue() throws Exception {
        gateway.setSearchResults(FakePortsGateway.librarySearchResults());
        setQuery("py");
        UiTestSupport.awaitFx(() -> resultCount() == 1);

        assertEquals("1 result for “py”", text("#metaLead"));
        assertEquals("2 library subports hidden", text("#metaDetail"));
        assertEquals(1, gateway.searchCalls());

        CheckBox hide = (CheckBox) lookup("#hideLibraryCheck");
        robotInteract(() -> hide.setSelected(false));
        UiTestSupport.awaitFx(() -> resultCount() == 3);

        assertEquals("3 results for “py”", text("#metaLead"));
        assertFalse(UiTestSupport.onFx(() -> node("#metaDetail").isVisible()),
                "a zero hidden count leaves no detail slot");
        assertEquals(1, gateway.searchCalls());
    }

    @Test
    void aSingleMatchUsesTheSingularCountInEveryLocale(FxRobot robot) throws Exception {
        gateway.setSearchResults(FakePortsGateway.librarySearchResults());
        setQuery("py");
        UiTestSupport.awaitFx(() -> resultCount() == 1);
        assertEquals("1 result for “py”", text("#metaLead"));

        robot.interact(() -> context.i18n().setLocale(Locale.GERMAN));
        UiTestSupport.awaitFx(() -> "1 Ergebnis für „py“".equals(text("#metaLead")));
        assertEquals(1, gateway.searchCalls(), "the count copy never re-runs the query");
    }

    @Test
    void fillerRowsBelowTheLastResultCarryNoSeparators(FxRobot robot) throws Exception {
        gateway.setSearchResults(FakePortsGateway.librarySearchResults());
        setQuery("py");
        UiTestSupport.awaitFx(() -> resultCount() == 1);
        robot.interact(() -> {
            stage.getScene().getRoot().applyCss();
            stage.getScene().getRoot().layout();
        });

        List<TableRow<?>> empty = new ArrayList<>();
        List<TableRow<?>> filled = new ArrayList<>();
        for (Node node : results.lookupAll(".table-row-cell")) {
            if (node instanceof TableRow<?> row) {
                (row.isEmpty() ? empty : filled).add(row);
            }
        }
        assertFalse(empty.isEmpty(), "the viewport keeps filler rows below the last result");
        assertTrue(empty.stream().noneMatch(SearchViewTest::hasVisibleBottomBorder),
                "filler rows draw no separator, matching the Installed table");
        assertTrue(filled.stream().anyMatch(SearchViewTest::hasVisibleBottomBorder),
                "result rows keep their separator");
    }

    /** True when the row's own border paints a visible bottom stroke. */
    private static boolean hasVisibleBottomBorder(TableRow<?> row) {
        Border border = row.getBorder();
        if (border == null) {
            return false;
        }
        for (BorderStroke stroke : border.getStrokes()) {
            if (stroke.getBottomStroke() instanceof Color color && color.getOpacity() > 0) {
                return true;
            }
        }
        return false;
    }

    @Test
    void catalogMetaShowsOneBundledOfflineLine() throws Exception {
        assertEquals("", text("#metaLead"));
        assertEquals("Bundled with Ports GUI · works offline", text("#metaDetail"));
        assertNull(node("#titleLabel"));
        assertNull(node("#offlineLabel"));
        assertNull(node("#bundledPill"));
        assertNull(node("#zeroCliPill"));
        assertEquals(0, gateway.searchCalls());
    }

    @Test
    void catalogHeadIsPopularPortsWithSelectInstruction() throws Exception {
        assertEquals("Popular ports", text("#catalogTitle"));
        assertEquals("Grouped by workflow. Select a port to preview an install.",
                text("#catalogNote"));
        assertFalse(text("#catalogNote").contains("Click"));
    }

    @Test
    void catalogRowsUseThePrototypeTypeScaleAndNoChevron(FxRobot robot) throws Exception {
        robot.interact(() -> context.state().replacePorts(
                List.of(new PortRow(new PortEntry("git", "2.47.0_0", true), null))));
        UiTestSupport.awaitFx(() -> node("#catalogRow-git") != null
                && node("#catalogRow-git").lookup(".catalog-badge") != null);

        Node row = node("#catalogRow-git");
        assertNull(row.lookup(".catalog-chev"), "catalog rows have no chevron");
        assertEquals(40.0, UiTestSupport.onFx(row::getBoundsInLocal).getHeight(), 0.5);
        assertEquals(12.5, fontSize(row, ".catalog-name"), 0.01);
        assertEquals(11.0, fontSize(row, ".catalog-desc"), 0.01);
        assertEquals(10.0, fontSize(row, ".catalog-badge"), 0.01);
        assertEquals(16.0,
                UiTestSupport.onFx(() -> row.lookup(".catalog-badge").getBoundsInLocal())
                        .getHeight(), 0.5);
    }

    @Test
    void catalogRowsSpeakNameSummaryAndInstalledState(FxRobot robot) throws Exception {
        robot.interact(() -> context.state().replacePorts(
                List.of(new PortRow(new PortEntry("git", "2.47.0_0", true), null))));
        UiTestSupport.awaitFx(() -> node("#catalogRow-git") != null
                && node("#catalogRow-git").lookup(".catalog-badge") != null);

        String spoken = UiTestSupport.onFx(node("#catalogRow-git")::getAccessibleText);
        assertTrue(spoken.startsWith("git. "), spoken);
        assertTrue(spoken.endsWith(". Installed"), spoken);
        assertEquals("Search ports, descriptions or categories…",
                UiTestSupport.onFx(queryField::getAccessibleText));
    }

    @Test
    void resultsHeaderShowsPortAndCategoryAt29Px() throws Exception {
        setQuery("li");
        UiTestSupport.awaitFx(() -> resultCount() == 3);
        UiTestSupport.awaitFx(() -> results.lookup(".column-header-background") != null);

        assertEquals(List.of("Port", "Category"), headerTexts());
        Node header = results.lookup(".column-header-background");
        assertEquals(29.0, UiTestSupport.onFx(header::getBoundsInLocal).getHeight(), 0.5);
    }

    @Test
    void resultRowsAre34PxSingleLineWithSelectionFill(FxRobot robot) throws Exception {
        gateway.setSearchResults(List.of(new PortSearchHit("py310-requests", "2.32",
                List.of("python"), "Python HTTP library")));
        robot.interact(() -> context.state().replacePorts(List.of(
                new PortRow(new PortEntry("py310-requests", "2.32_0", true), null))));
        CheckBox hide = (CheckBox) lookup("#hideLibraryCheck");
        robot.interact(() -> hide.setSelected(false));
        setQuery("py");

        UiTestSupport.awaitFx(() -> resultCount() == 1 && results.lookup(".result-name") != null);
        UiTestSupport.awaitFx(() -> results.lookup(".table-row-cell") != null);
        Node row = results.lookup(".table-row-cell");
        assertEquals(34.0, UiTestSupport.onFx(row::getBoundsInLocal).getHeight(), 0.5);
        assertNull(results.lookup(".result-desc"), "no description sub-label");
        assertNull(results.lookup(".result-chev"), "no chevron on result rows");
        UiTestSupport.awaitFx(() -> results.lookup(".installed-badge") != null
                && results.lookup(".installed-badge").isVisible());
        UiTestSupport.awaitFx(() -> results.lookup(".subport-badge") != null
                && results.lookup(".subport-badge").isVisible());

        select(robot, "py310-requests");
        assertTrue(UiTestSupport.onFx(() -> results.getSelectionModel().getSelectedItem() != null));
    }

    @Test
    void selectionWiringOpensAndRefreshesThePreview(FxRobot robot) throws Exception {
        setQuery("li");
        UiTestSupport.awaitFx(() -> resultCount() == 3);
        select(robot, "libpng");
        UiTestSupport.awaitFx(() -> "libpng".equals(text("#installPreviewName")));

        select(robot, "aom");
        UiTestSupport.awaitFx(() -> "aom".equals(text("#installPreviewName")));
        assertTrue(UiTestSupport.onFx(() -> node("#detailPanel").isVisible()));

        setQuery("");
        UiTestSupport.awaitFx(() -> node("#curatedScroll").isVisible());
        assertFalse(UiTestSupport.onFx(() -> node("#detailPanel").isVisible()),
                "clearing the query leaves no stale preview");
    }

    @Test
    void arrowsEndsAndSpaceDriveTheResultSelectionAndPreview(FxRobot robot) throws Exception {
        setQuery("li");
        UiTestSupport.awaitFx(() -> resultCount() == 3);
        robot.interact(results::requestFocus);
        UiTestSupport.awaitFx(results::isFocused);

        robot.push(KeyCode.DOWN);
        assertEquals(0, UiTestSupport.onFx(
                () -> results.getSelectionModel().getSelectedIndex()));
        robot.push(KeyCode.DOWN);
        assertEquals(1, UiTestSupport.onFx(
                () -> results.getSelectionModel().getSelectedIndex()));
        robot.push(KeyCode.END);
        assertEquals(2, UiTestSupport.onFx(
                () -> results.getSelectionModel().getSelectedIndex()));
        robot.push(KeyCode.DOWN);
        assertEquals(2, UiTestSupport.onFx(
                () -> results.getSelectionModel().getSelectedIndex()));
        robot.push(KeyCode.HOME);
        assertEquals(0, UiTestSupport.onFx(
                () -> results.getSelectionModel().getSelectedIndex()));
        UiTestSupport.awaitFx(() -> "libpng".equals(text("#installPreviewName")));

        robot.push(KeyCode.SPACE);
        assertEquals(0, UiTestSupport.onFx(
                () -> results.getSelectionModel().getSelectedIndex()));
        UiTestSupport.awaitFx(() -> "libpng".equals(text("#installPreviewName")));
        assertTrue(UiTestSupport.onFx(results::isFocused));
    }

    @Test
    void localeSwitchOnBrowseRetranslatesInstalledBadgeCells(FxRobot robot) throws Exception {
        robot.interact(() -> context.state().replacePorts(
                List.of(new PortRow(new PortEntry("zlib", "1.3.1_0", true), null))));
        chooseCategory(robot, "Developer & CLI");
        UiTestSupport.awaitFx(() -> gateway.browseCalls() == 1 && resultCount() == 4
                && results.lookup(".installed-badge") != null);
        assertEquals("Installed",
                UiTestSupport.onFx(() -> ((Label) results.lookup(".installed-badge")).getText()));

        robot.interact(() -> context.i18n().setLocale(Locale.GERMAN));

        UiTestSupport.awaitFx(() -> results.lookup(".installed-badge") != null
                && "Installiert".equals(
                        ((Label) results.lookup(".installed-badge")).getText()));
        assertEquals(1, gateway.browseCalls(), "locale switch never refetches the group");
    }

    @Test
    void hiddenCountFollowsQueryCategoryAndToggle(FxRobot robot) throws Exception {
        gateway.setSearchResults(List.of(
                new PortSearchHit("py310-requests", "2.32", List.of("python"), "Python HTTP library"),
                new PortSearchHit("p5.32-foo", "1.0", List.of("perl"), "Perl module"),
                new PortSearchHit("libpng", "1.6.43", List.of("graphics"), "PNG image library"),
                new PortSearchHit("zlib", "1.3.1", List.of("archivers"),
                        "zlib lossless data-compression library")));
        setQuery("po");
        UiTestSupport.awaitFx(() -> resultCount() == 2);
        assertEquals("2 library subports hidden", text("#metaDetail"));

        chooseCategory(robot, "graphics");
        UiTestSupport.awaitFx(() -> resultCount() == 1);
        assertEquals("1 result for “po”", text("#metaLead"));
        assertFalse(UiTestSupport.onFx(() -> node("#metaDetail").isVisible()),
                "a graphics-only result drops no library subport");

        chooseCategory(robot, "All categories");
        UiTestSupport.awaitFx(() -> resultCount() == 2);
        assertEquals("2 library subports hidden", text("#metaDetail"));

        CheckBox hide = (CheckBox) lookup("#hideLibraryCheck");
        robot.interact(() -> hide.setSelected(false));
        UiTestSupport.awaitFx(() -> resultCount() == 4);
        assertFalse(UiTestSupport.onFx(() -> node("#metaDetail").isVisible()));
        assertEquals(1, gateway.searchCalls());
    }

    @Test
    void installedPreviewOffersShowInInstalledOnly(FxRobot robot) throws Exception {
        AtomicReference<String> selected = new AtomicReference<>();
        robot.interact(() -> context.actions().bindInstalledActions(() -> { }, selected::set));
        setQuery("li");
        UiTestSupport.awaitFx(() -> resultCount() == 3);
        select(robot, "zlib");
        UiTestSupport.awaitFx(() -> "zlib".equals(text("#installPreviewName")));

        assertTrue(text("#installPreviewInstalledHint").contains("1.3.1_0"));
        assertNotNull(node("#installPreviewShowInstalled"));
        assertNull(node("#installPreviewInstall"));

        robot.interact(() -> ((Button) node("#installPreviewShowInstalled")).fire());
        assertEquals("zlib", selected.get());
    }

    @Test
    void emptyIncludeLibraryRevealsRowsWithoutANewQuery(FxRobot robot) throws Exception {
        gateway.setSearchResults(List.of(
                new PortSearchHit("py310-requests", "2.32", List.of("python"), "Python HTTP library"),
                new PortSearchHit("p5.32-foo", "1.0", List.of("perl"), "Perl module")));
        setQuery("py");
        UiTestSupport.awaitFx(() -> node("#statePanel").isVisible());

        assertEquals("No matches", text("#stateTitle"));
        assertEquals("Try a shorter query, or include library subports.", stateBody());
        assertEquals("0 results for “py”", text("#metaLead"));
        assertEquals("2 library subports hidden", text("#metaDetail"));
        assertEquals(0, resultCount());
        assertEquals(1, gateway.searchCalls());

        robot.clickOn("#stateAction");
        UiTestSupport.awaitFx(() -> resultCount() == 2);

        assertEquals(1, gateway.searchCalls(), "the reveal recomputes the fetched set only");
        assertFalse(UiTestSupport.onFx(() -> node("#statePanel").isVisible()));
        assertEquals("2 results for “py”", text("#metaLead"));
    }

    @Test
    void errorPanelRetriesWithoutLeakingTheRawMessage(FxRobot robot) throws Exception {
        gateway.failSearch(true);
        setQuery("zl");
        UiTestSupport.awaitFx(() -> node("#statePanel").isVisible());

        assertEquals("Search unavailable", text("#stateTitle"));
        assertTrue(stateBody().startsWith("MacPorts did not answer."));
        assertTrue(stateBody().contains("port"));
        assertFalse(stateBody().contains("index is locked"),
                "the raw process message never reaches the view");
        assertEquals("", text("#metaLead"));
        assertEquals(0, resultCount());

        gateway.failSearch(false);
        gateway.setSearchResults(List.of(new PortSearchHit("zlib", "1.3.1",
                List.of("archivers"), "zlib lossless data-compression library")));
        robot.interact(() -> ((Button) node("#stateAction")).fire());
        UiTestSupport.awaitFx(() -> resultCount() == 1);

        assertFalse(UiTestSupport.onFx(() -> node("#statePanel").isVisible()));
        assertEquals(2, gateway.searchCalls());
    }

    @Test
    void selectingALowCatalogCardScrollsItIntoTheViewport(FxRobot robot) throws Exception {
        ScrollPane scroll = (ScrollPane) node("#curatedScroll");
        Node low = node("#catalogRow-KeePassXC");
        assertNotNull(low, "the system group is part of the bundled catalog");
        assertEquals(0.0, UiTestSupport.onFx(scroll::getVvalue), 0.001);

        robot.clickOn(low);

        UiTestSupport.awaitFx(() -> "KeePassXC".equals(text("#installPreviewName")));
        UiTestSupport.awaitFx(() -> scroll.getVvalue() > 0.2);
        assertTrue(UiTestSupport.onFx(() -> {
            Bounds viewport = scroll.getViewportBounds();
            Node content = scroll.getContent();
            Bounds row = content.sceneToLocal(low.localToScene(low.getBoundsInLocal()));
            double offset = scroll.getVvalue()
                    * (content.getLayoutBounds().getHeight() - viewport.getHeight());
            double top = row.getMinY() - offset;
            return top >= 0 && top + row.getHeight() <= viewport.getHeight();
        }), "the clicked card lands inside the viewport after the one-column reflow");
    }

    @Test
    void localeSwitchRetranslatesWithoutRerunningTheSearch(FxRobot robot) throws Exception {
        setQuery("li");
        UiTestSupport.awaitFx(() -> resultCount() == 3);
        select(robot, "libpng");
        UiTestSupport.awaitFx(() -> "libpng".equals(text("#installPreviewName")));

        robot.interact(() -> context.i18n().setLocale(Locale.GERMAN));

        UiTestSupport.awaitFx(() -> "3 Ergebnisse für „li“".equals(text("#metaLead")));
        assertEquals("Port", columnText(0));
        assertEquals("Kategorie", columnText(1));
        assertEquals("libpng", text("#installPreviewName"));
        assertEquals("libpng", UiTestSupport.onFx(
                () -> results.getSelectionModel().getSelectedItem().name()));
        assertEquals(1, gateway.searchCalls(), "a locale switch never re-runs the query");
    }

    @Test
    void catalogRowClickOpensTheInstallPreviewWithoutACliSearch(FxRobot robot) throws Exception {
        PseudoClass selected = PseudoClass.getPseudoClass("selected");
        Node row = node("#catalogRow-git");

        robot.clickOn("#catalogRow-git");

        UiTestSupport.awaitFx(() -> "git".equals(text("#installPreviewName")));
        assertEquals(1, gateway.previewCalls());
        assertEquals(0, gateway.searchCalls());
        assertTrue(UiTestSupport.onFx(() -> node("#detailPanel").isVisible()));
        assertTrue(label("#installPreviewDescription").isWrapText());
        assertTrue(UiTestSupport.onFx(() -> node("#curatedScroll").isVisible()),
                "the popular grid stays visible beside the preview");
        assertFalse(UiTestSupport.onFx(() -> node("#resultsTable").isVisible()),
                "the curated stage never shows the CLI result table");
        assertTrue(UiTestSupport.onFx(() -> row.getPseudoClassStates().contains(selected)),
                "the clicked card is highlighted");

        robot.clickOn("#catalogRow-ripgrep");
        UiTestSupport.awaitFx(() -> "ripgrep".equals(text("#installPreviewName")));
        assertTrue(UiTestSupport.onFx(() -> node("#curatedScroll").isVisible()),
                "the grid stays clickable while the preview is open");
        assertFalse(UiTestSupport.onFx(() -> row.getPseudoClassStates().contains(selected)),
                "only the current card keeps the highlight");
        Node current = node("#catalogRow-ripgrep");
        assertTrue(UiTestSupport.onFx(() -> current.getPseudoClassStates().contains(selected)));

        robot.interact(() -> ((Button) node("#installPreviewClose")).fire());
        UiTestSupport.awaitFx(() -> !node("#detailPanel").isVisible());
        assertTrue(UiTestSupport.onFx(() -> node("#curatedScroll").isVisible()),
                "closing the preview keeps the cards");
        assertFalse(UiTestSupport.onFx(() -> current.getPseudoClassStates().contains(selected)),
                "closing the preview clears the card highlight");
    }

    @Test
    void liveCategoryBrowseKeepsShippedCountsAndRows(FxRobot robot) throws Exception {
        robot.interact(() -> context.state().replacePorts(
                List.of(new PortRow(new PortEntry("zlib", "1.3.1_0", true), null))));
        chooseCategory(robot, "Developer & CLI");

        UiTestSupport.awaitFx(() -> gateway.browseCalls() == 1 && resultCount() == 4);
        assertEquals(0, gateway.searchCalls());
        assertEquals(List.of("git", "ripgrep", "python313", "zlib"), resultNames());
        assertEquals("Developer & CLI", text("#metaLead"));
        assertEquals("1 installed of 4", text("#metaDetail"));
        assertFalse(UiTestSupport.onFx(() -> node("#curatedScroll").isVisible()));
    }

    @Test
    void failedBrowseTryAgainRetriesTheSameGroup(FxRobot robot) throws Exception {
        gateway.failBrowse(true);
        chooseCategory(robot, "Developer & CLI");
        UiTestSupport.awaitFx(() -> gateway.browseCalls() == 1
                && node("#statePanel").isVisible());

        assertEquals("Search unavailable", text("#stateTitle"));
        Node action = node("#stateAction");
        assertTrue(UiTestSupport.onFx(action::isVisible));
        assertEquals("Try Again",
                UiTestSupport.onFx(() -> ((Button) action).getText()));

        gateway.failBrowse(false);
        robot.interact(() -> ((Button) action).fire());
        UiTestSupport.awaitFx(() -> gateway.browseCalls() == 2 && resultCount() == 4);

        assertFalse(UiTestSupport.onFx(() -> node("#statePanel").isVisible()));
        assertEquals("Developer & CLI", text("#metaLead"));
        assertEquals(0, gateway.searchCalls());
    }

    @Test
    void staleSearchResponseIsDropped() throws Exception {
        CompletableFuture<List<PortSearchHit>> first = gateway.queueSearchAnswer();
        CompletableFuture<List<PortSearchHit>> second = gateway.queueSearchAnswer();

        setQuery("zl");
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> gateway.searchCalls() == 1);
        setQuery("curl");
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> gateway.searchCalls() == 2);

        second.complete(List.of(new PortSearchHit("curl", "8.0", List.of("net"),
                "URL transfer tool")));
        UiTestSupport.awaitFx(() -> resultNames().contains("curl"));
        first.complete(List.of(new PortSearchHit("zlib", "1.3.1", List.of("archivers"),
                "zlib library")));
        WaitForAsyncUtils.waitForFxEvents();

        assertEquals(List.of("curl"), resultNames());
    }

    @Test
    void enterOnTheResultsListOpensTheTopPreview(FxRobot robot) throws Exception {
        setQuery("li");
        UiTestSupport.awaitFx(() -> resultCount() == 3);

        robot.interact(results::requestFocus);
        UiTestSupport.awaitFx(results::isFocused);
        robot.push(KeyCode.ENTER);

        UiTestSupport.awaitFx(() -> "libpng".equals(text("#installPreviewName")));
        assertEquals(1, gateway.previewCalls());
    }

    private double fontSize(Node row, String selector) {
        return UiTestSupport.onFx(() -> ((Label) row.lookup(selector)).getFont().getSize());
    }

    private List<String> headerTexts() {
        return UiTestSupport.onFx(() -> results.getColumns().stream()
                .map(TableColumn::getText).toList());
    }

    private String columnText(int index) {
        return UiTestSupport.onFx(() -> results.getColumns().get(index).getText());
    }

    private String stateBody() {
        return UiTestSupport.onFx(() -> {
            TextFlow flow = (TextFlow) stage.getScene().getRoot().lookup("#stateText");
            StringBuilder text = new StringBuilder();
            for (Node child : flow.getChildren()) {
                text.append(((Text) child).getText());
            }
            return text.toString();
        });
    }

    private MenuButton categoryMenu() {
        return (MenuButton) lookup("#categoryFilter");
    }

    /** Fires one category pop-up item, as a pointer click would. */
    private void chooseCategory(FxRobot robot, String label) {
        MenuItem item = UiTestSupport.onFx(() -> categoryMenu().getItems().stream()
                .filter(candidate -> label.equals(candidate.getText()))
                .findFirst().orElse(null));
        assertNotNull(item, "missing category option " + label);
        robot.interact(item::fire);
        WaitForAsyncUtils.waitForFxEvents();
    }

    private void select(FxRobot robot, String name) {
        int index = UiTestSupport.onFx(() -> {
            for (int i = 0; i < results.getItems().size(); i++) {
                if (results.getItems().get(i).name().equals(name)) {
                    return i;
                }
            }
            return -1;
        });
        assertTrue(index >= 0, "missing result " + name);
        int selected = index;
        robot.interact(() -> results.getSelectionModel().select(selected));
        WaitForAsyncUtils.waitForFxEvents();
    }

    private void setQuery(String value) {
        WaitForAsyncUtils.waitForAsyncFx(1000, () -> queryField.setText(value));
        WaitForAsyncUtils.waitForFxEvents();
    }

    private void robotInteract(Runnable action) {
        WaitForAsyncUtils.waitForAsyncFx(1000, () -> {
            action.run();
            return null;
        });
    }

    private int resultCount() {
        return UiTestSupport.onFx(() -> results.getItems().size());
    }

    private List<String> resultNames() {
        return UiTestSupport.onFx(() -> results.getItems().stream()
                .map(PortSearchHit::name).toList());
    }

    private String text(String selector) {
        return UiTestSupport.text(stage, selector);
    }

    private Label label(String selector) {
        return (Label) lookup(selector);
    }

    /** Current scene's node, read on the FX thread so no pulse can mutate it mid-lookup. */
    private Node node(String selector) {
        return UiTestSupport.node(stage, selector);
    }

    private Node lookup(String selector) {
        Node node = node(selector);
        assertNotNull(node, selector);
        return node;
    }

    private static final class RecordingUrlOpener implements UrlOpener {

        private final List<String> calls = new CopyOnWriteArrayList<>();

        @Override
        public void open(String url) {
            calls.add(url);
        }
    }
}
