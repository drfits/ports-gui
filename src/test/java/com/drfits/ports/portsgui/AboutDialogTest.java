package com.drfits.ports.portsgui;

import com.drfits.ports.portsgui.backend.UrlOpener;
import com.drfits.ports.portsgui.core.MacPortsStatus;
import com.drfits.ports.portsgui.core.Messages;
import com.drfits.ports.portsgui.ui.AboutModel;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Labeled;
import javafx.scene.control.ScrollPane;
import javafx.scene.image.ImageView;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Background;
import javafx.scene.layout.Border;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;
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
import java.util.Locale;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Headless contract of the compact About card: one title, three facts, dismiss paths. */
@ExtendWith(ApplicationExtension.class)
class AboutDialogTest {

    private static final String TITLE = "About Ports GUI";
    private static final double CARD_WIDTH = 420;

    private Path home;
    private Stage stage;
    private AppContext context;
    private FakePortsGateway gateway;
    private RecordingUrlOpener opener;

    @Start
    void start(Stage stage) throws IOException {
        this.stage = stage;
        home = Files.createTempDirectory("ports-gui-about");
        gateway = FakePortsGateway.standard();
        opener = new RecordingUrlOpener();
        context = UiTestSupport.show(stage, home, UiTestSupport.MAIN_VIEW, gateway,
                FakeDiskUsagePort.standard(), opener);
    }

    @AfterEach
    void tearDown() {
        context.close();
        UiTestSupport.deleteRecursively(home);
    }

    @Test
    void cardFitsAt1000x660WithoutScrollingInEnAndRu(FxRobot robot) throws Exception {
        robot.interact(() -> context.actions().about());
        Node about = awaitAbout(robot);
        assertFits(robot, about);

        robot.interact(() -> context.i18n().setLocale(Locale.forLanguageTag("ru")));
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> "О Ports GUI".equals(
                about.getAccessibleText()));
        assertFits(robot, about);
    }

    @Test
    void oneVisibleTitleAndStableAccessibleName(FxRobot robot) throws Exception {
        robot.interact(() -> context.actions().about());
        Node about = awaitAbout(robot);
        assertEquals(TITLE, about.getAccessibleText());
        Label shellTitle = (Label) about.lookup("#aboutShellTitle");
        assertEquals(TITLE, shellTitle.getText());
        assertFalse(shellTitle.isVisible(), "the shell header label is collapsed");
        assertFalse(shellTitle.isManaged());
        assertEquals(1, visibleTitles(about), "the hero owns the only visible title");
        assertEquals("Ports GUI", ((Label) about.lookup("#aboutName")).getText());
    }

    @Test
    void threeFactRowsWithMonoPrefixAndResolvedTheme(FxRobot robot) throws Exception {
        awaitLoaded(robot);
        useStatus(robot, new MacPortsStatus.Available("2.12.7", Path.of("/usr/local/bin/port")));
        int callsBefore = awaitGatewayIdle();

        robot.interact(() -> context.actions().about());
        Node about = awaitAbout(robot);

        assertEquals("MacPorts", text(about, "#aboutMacPortsLabel"));
        assertEquals("2.12.7 at /usr/local", rowText(about, "#aboutMacPorts"));
        assertEquals("2.12.7 at ", text(about, "#aboutMacPortsValue"));
        assertEquals("/usr/local", text(about, "#aboutMacPortsPrefix"));
        assertTrue(((Label) about.lookup("#aboutMacPortsPrefix"))
                .getStyleClass().contains("mono"), "the prefix carries the mono token");
        assertEquals("System", text(about, "#aboutSystemLabel"));
        assertTrue(rowText(about, "#aboutSystem").contains(" · "));
        assertEquals("Theme", text(about, "#aboutThemeLabel"));
        assertEquals("Light", rowText(about, "#aboutTheme"));
        assertNull(about.lookup("#aboutLocales"), "the Locales row is gone");
        assertNull(about.lookup("#aboutShortcutsTitle"), "the shortcuts block is gone");
        assertNotNull(((ImageView) about.lookup("#aboutIcon")).getImage());
        assertEquals(callsBefore, gateway.totalCallCount(), "About never starts a MacPorts call");

        robot.clickOn("#aboutClose");
        awaitNoAbout(robot);
        robot.interact(() -> context.themeManager().toggle());
        robot.interact(() -> context.actions().about());
        Node dark = awaitAbout(robot);
        assertEquals("Dark", rowText(dark, "#aboutTheme"));
    }

    @Test
    void copyrightRendersQuietAndUnclipped(FxRobot robot) throws Exception {
        robot.interact(() -> context.actions().about());
        Node about = awaitAbout(robot);
        robot.interact(() -> {
            about.getScene().getRoot().applyCss();
            about.getScene().getRoot().layout();
        });
        Label copyright = (Label) about.lookup("#aboutCopyright");
        Label subtle = (Label) about.lookup("#aboutMacPortsLabel");

        assertEquals(new Messages(Locale.ENGLISH).t("about.copyright"), copyright.getText());
        assertTrue(copyright.getText().contains("© 2026 Evgeniy Fitsner"));
        assertEquals(11, copyright.getFont().getSize(), 0.01, "the quiet 11 px line");
        assertEquals(subtle.getTextFill(), copyright.getTextFill(), "the subtle token resolves");
        assertTrue(copyright.getWidth() > 0 && copyright.getWidth() <= CARD_WIDTH,
                "the copyright stays inside the card");
    }

    @Test
    void creditIsPlainTextWithoutCalloutChrome(FxRobot robot) throws Exception {
        robot.interact(() -> context.actions().about());
        Node about = awaitAbout(robot);
        robot.interact(() -> about.getScene().getRoot().applyCss());
        Label note = (Label) about.lookup("#aboutNote");
        Label version = (Label) about.lookup("#aboutVersion");

        assertTrue(note.getText().startsWith("Ports GUI reads MacPorts read-only"));
        assertEquals(11.5, note.getFont().getSize(), 0.01, "the credit type step");
        assertEquals(version.getTextFill(), note.getTextFill(), "the muted token resolves");
        assertTrue(note.getBackground() == null, "the promise is not a filled callout");
        Border border = note.getBorder();
        assertTrue(border == null || border.getStrokes().isEmpty(), "the credit has no border");
        assertTrue(note.getStyleClass().contains("about-credit"));
        assertFalse(note.getStyleClass().contains("about-note"), "the callout shell is gone");
    }

    @Test
    void labelledRepositoryLinkWrapsUrlOpener(FxRobot robot) throws Exception {
        robot.interact(() -> context.actions().about());
        Node about = awaitAbout(robot);
        String label = "Source code and releases on GitHub";

        assertEquals(label, text(about, "#aboutLink"));
        assertEquals(label, about.lookup("#aboutLink").getAccessibleText());
        assertNotNull(about.lookup("#aboutLinkGlyph"), "the external glyph renders");
        assertFalse(label.contains("http"), "the visible label is not the raw URL");
        robot.clickOn("#aboutLink");
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> opener.calls().size() == 1);
        assertEquals(List.of(AboutModel.REPOSITORY), opener.calls());
    }

    @Test
    void singleNeutralCloseIsDefaultAndReturnDismisses(FxRobot robot) throws Exception {
        robot.interact(() -> context.actions().about());
        Node about = awaitAbout(robot);
        List<Button> buttons = ((Parent) about.lookup("#aboutShellFoot"))
                .getChildrenUnmodifiable().stream()
                .filter(Button.class::isInstance).map(Button.class::cast).toList();
        assertEquals(1, buttons.size(), "exactly one footer action");
        Button close = buttons.get(0);
        assertEquals("aboutClose", close.getId());
        assertFalse(close.getStyleClass().contains("accent"), "dismissing is not the accent verb");
        assertTrue(close.isDefaultButton());
        assertNeutralSurface(robot, about);
        robot.push(KeyCode.ENTER);
        awaitNoAbout(robot);

        robot.interact(() -> context.themeManager().toggle());
        robot.interact(() -> context.actions().about());
        Node dark = awaitAbout(robot);
        assertTrue(((Button) dark.lookup("#aboutClose")).isDefaultButton());
        assertNeutralSurface(robot, dark);
        robot.clickOn("#aboutClose");
        awaitNoAbout(robot);
    }

    /** bug-001: the default button must not resolve the accent fill in either theme. */
    private static void assertNeutralSurface(FxRobot robot, Node about) {
        Color[] fills = new Color[2];
        robot.interact(() -> {
            about.getScene().getRoot().applyCss();
            about.getScene().getRoot().layout();
            Button close = (Button) about.lookup("#aboutClose");
            Region card = (Region) about.lookup("#aboutShellCard");
            fills[0] = (Color) close.getBackground().getFills().get(1).getFill();
            fills[1] = (Color) card.getBackground().getFills().get(0).getFill();
        });
        assertEquals(fills[1], fills[0],
                "Close paints -color-bg-default (the card surface), never accent-emphasis");
    }

    @Test
    void escapeAndBackdropDismissOnce(FxRobot robot) throws Exception {
        robot.interact(() -> context.actions().about());
        Node about = awaitAbout(robot);
        robot.interact(() -> stage.getScene().getRoot().fireEvent(
                new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ESCAPE,
                        false, false, false, false)));
        awaitNoAbout(robot);

        robot.interact(() -> context.actions().about());
        Node reopened = awaitAbout(robot);
        robot.interact(() -> reopened.lookup("#aboutShellBackdrop").fireEvent(press()));
        awaitNoAbout(robot);
        assertEquals(0, showingAbout(robot));
    }

    @Test
    void theAboutCardTakesTheActiveThemeBackground(FxRobot robot) throws Exception {
        robot.interact(() -> context.themeManager().toggle());
        robot.interact(() -> context.actions().about());
        Node about = awaitAbout(robot);
        double dark = backgroundBrightness(robot, about);
        assertTrue(dark >= 0 && dark < 0.5, "dark theme paints the card dark, got " + dark);
        assertEquals("Dark", rowText(about, "#aboutTheme"));

        robot.clickOn("#aboutClose");
        awaitNoAbout(robot);
        robot.interact(() -> context.themeManager().toggle());
        robot.interact(() -> context.actions().about());
        Node light = awaitAbout(robot);
        double brightness = backgroundBrightness(robot, light);
        assertTrue(brightness > 0.5, "light theme paints the card light, got " + brightness);
        assertEquals("Light", rowText(light, "#aboutTheme"));
    }

    @Test
    void tenOpenCloseCyclesLeaveNoOrphanCard(FxRobot robot) throws Exception {
        for (int i = 0; i < 10; i++) {
            robot.interact(() -> context.actions().about());
            awaitAbout(robot);
            assertEquals(1, showingAbout(robot), "cycle " + i);
            robot.clickOn("#aboutClose");
            awaitNoAbout(robot);
        }

        robot.interact(() -> context.actions().about());
        assertNotNull(awaitAbout(robot), "About must still open after ten cycles");
    }

    @Test
    void everyMacPortsStateRendersItsOwnText(FxRobot robot) throws Exception {
        awaitLoaded(robot);
        record State(String expected, MacPortsStatus status) {
        }
        List<State> states = List.of(
                new State("checking…", new MacPortsStatus.Checking()),
                new State("not installed", new MacPortsStatus.NotFound()),
                new State("error: boom", new MacPortsStatus.Failed("boom")),
                new State("unknown at /opt/local",
                        new MacPortsStatus.Available("", Path.of("/opt/local/bin/port"))));

        for (State state : states) {
            useStatus(robot, state.status());
            robot.interact(() -> context.actions().about());
            Node about = awaitAbout(robot);
            assertEquals(state.expected(), rowText(about, "#aboutMacPorts"));
            robot.clickOn("#aboutClose");
            awaitNoAbout(robot);
        }
    }

    private void assertFits(FxRobot robot, Node about) {
        double[] sizes = new double[3];
        robot.interact(() -> {
            Parent root = about.getScene().getRoot();
            root.applyCss();
            root.layout();
            Region card = (Region) about.lookup("#aboutShellCard");
            ScrollPane body = (ScrollPane) about.lookup("#aboutShellBody");
            sizes[0] = card.getWidth();
            sizes[1] = body.getContent().getLayoutBounds().getHeight();
            sizes[2] = body.getViewportBounds().getHeight();
        });

        assertTrue(sizes[0] > 0 && sizes[0] <= CARD_WIDTH,
                "card width must stay within 420 px, got " + sizes[0]);
        assertTrue(sizes[1] <= sizes[2] + 1,
                "body must fit without scrolling: " + sizes[1] + " > " + sizes[2]);
        Node scrollBar = about.lookup("#aboutShellBody .scroll-bar:vertical");
        assertTrue(scrollBar == null || !scrollBar.isVisible(), "no visible vertical scrollbar");
    }

    private static long visibleTitles(Node about) {
        return about.lookupAll(".label").stream()
                .filter(node -> node instanceof Label label && label.isVisible()
                        && label.isManaged() && "Ports GUI".equals(label.getText()))
                .count();
    }

    /** Concatenates the value cell's visible label segments in layout order. */
    private static String rowText(Node about, String selector) {
        Node cell = about.lookup(selector);
        assertNotNull(cell, selector);
        StringBuilder text = new StringBuilder();
        if (cell instanceof Parent parent) {
            for (Node child : parent.getChildrenUnmodifiable()) {
                if (child instanceof Label label && label.isVisible()) {
                    text.append(label.getText());
                }
            }
        }
        return text.toString();
    }

    private void useStatus(FxRobot robot, MacPortsStatus status) {
        robot.interact(() -> context.state().macPortsStatus().set(status));
    }

    /**
     * Waits for the startup refresh chain (the deferred one queues a second full read) to go
     * quiet, so a later gateway-call count cannot be moved by a straggler.
     */
    private int awaitGatewayIdle() throws Exception {
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> !context.state().loading().get());
        WaitForAsyncUtils.waitForFxEvents();
        return gateway.totalCallCount();
    }

    /** Brightness of the resolved card background, or {@code -1} when no fill resolves. */
    private static double backgroundBrightness(FxRobot robot, Node about) {
        double[] brightness = {-1};
        robot.interact(() -> {
            Region card = (Region) about.lookup("#aboutShellCard");
            card.applyCss();
            Background background = card.getBackground();
            if (background != null && !background.getFills().isEmpty()
                    && background.getFills().get(0).getFill() instanceof Color color) {
                brightness[0] = color.getBrightness();
            }
        });
        return brightness[0];
    }

    private static void awaitLoaded(FxRobot robot) throws Exception {
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () ->
                robot.lookup("#portsTable").tryQuery()
                        .map(node -> ((javafx.scene.control.TableView<?>) node).getItems().size() == 2)
                        .orElse(false));
    }

    private static Node awaitAbout(FxRobot robot) throws Exception {
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> {
            Node about = aboutNode(robot);
            return about != null && about.lookup("#aboutMacPortsLabel") != null;
        });
        return aboutNode(robot);
    }

    private static void awaitNoAbout(FxRobot robot) throws Exception {
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> aboutNode(robot) == null);
    }

    private static Node aboutNode(FxRobot robot) {
        return robot.lookup("#aboutShell").tryQuery().orElse(null);
    }

    private static long showingAbout(FxRobot robot) {
        return robot.lookup("#aboutShell").queryAll().size();
    }

    private static String text(Node about, String selector) {
        Labeled node = (Labeled) about.lookup(selector);
        assertNotNull(node, selector);
        return node.getText();
    }

    private static MouseEvent press() {
        return new MouseEvent(MouseEvent.MOUSE_PRESSED, 10, 10, 10, 10, MouseButton.PRIMARY, 1,
                false, false, false, false, true, false, false, true, false, true, null);
    }

    private static final class RecordingUrlOpener implements UrlOpener {

        private final List<String> calls = new CopyOnWriteArrayList<>();

        @Override
        public void open(String url) {
            calls.add(url);
        }

        List<String> calls() {
            return List.copyOf(calls);
        }
    }
}
