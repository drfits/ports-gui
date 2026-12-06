package com.drfits.ports.portsgui.ui.ports;

import com.drfits.ports.portsgui.core.PortDependencies;
import com.drfits.ports.portsgui.core.PortDetails;
import com.drfits.ports.portsgui.core.PortEntry;
import com.drfits.ports.portsgui.core.PortInfo;
import com.drfits.ports.portsgui.ui.I18n;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.Labeled;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.testfx.api.FxRobot;
import org.testfx.framework.junit5.ApplicationExtension;
import org.testfx.framework.junit5.Start;
import org.testfx.util.WaitForAsyncUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Dependency chips: installed navigation, missing state, empty note and the bounded cap. */
@ExtendWith(ApplicationExtension.class)
class PortInspectorDependenciesTest {

    private final List<String> opened = new ArrayList<>();
    private PortInspector inspector;
    private PortDetails details;

    @Start
    void start(Stage stage) {
        I18n i18n = new I18n(Locale.ENGLISH);
        SimpleBooleanProperty busy = new SimpleBooleanProperty(false);
        inspector = new PortInspector(new RecordingActions(opened), busy, busy, i18n);
        stage.setScene(new Scene(inspector, 360, 720));
        stage.show();
        details = new PortDetails(new PortInfo("", ""),
                new PortDependencies(List.of("libpng"), List.of("pkgconfig", "libtool")),
                List.of(), List.of("pkgconfig", "cmake"), List.of());
        show();
    }

    private void show() {
        PortRow row = new PortRow(new PortEntry("zlib", "1.3.1_0", true), null);
        inspector.show(row, details, Set.of("pkgconfig"), List.of(), null);
    }

    @Test
    void sectionShowsTitleCountAndLinkedDependencies() {
        VBox container = (VBox) inspector.lookup("#inspectorDependencies");
        assertEquals(8, container.getSpacing());
        assertEquals(4, container.getChildren().size(),
                "Dependencies head + chips, then the Required By head + list");
        assertEquals("Dependencies", title().getText());
        assertEquals("3", count().getText());

        FlowPane chips = chips();
        assertTrue(chips.getStyleClass().contains("dep-chips"));
        assertEquals(0.0, chips.getHgap());
        assertEquals(2.0, chips.getVgap());
        assertTrue(chips.getPrefWrapLength() > 0);
        assertEquals(5, chips.getChildren().size(), "3 links separated by 2 middle dots");
    }

    @Test
    void installedDependenciesArePlainNavigableLinks(FxRobot robot) {
        Hyperlink link = assertInstanceOf(Hyperlink.class, chip("pkgconfig"));
        assertEquals("Open pkgconfig", link.getAccessibleText());
        assertTrue(link.getStyleClass().contains("dep-link"));
        assertFalse(link.getStyleClass().contains("dep-chip"));
        assertNull(link.getGraphic(), "no dot: the link is text only");
        assertFalse(link.isMnemonicParsing(), "names come from the CLI: no mnemonic parsing");

        robot.interact(link::fire);

        assertEquals(List.of("pkgconfig"), opened);
    }

    @Test
    void missingDependenciesAreMutedWithoutAnAction(FxRobot robot) {
        Label missing = assertInstanceOf(Label.class, chip("libpng"));
        assertTrue(missing.getStyleClass().contains("inspector-dependency-missing"));
        assertEquals("Not installed", missing.getTooltip().getText());
        assertTrue(missing.getAccessibleText().contains("Not installed"));

        robot.clickOn(missing);
        WaitForAsyncUtils.waitForFxEvents();

        assertTrue(opened.isEmpty(), "a missing dependency must not navigate");
    }

    @Test
    void emptyDependenciesShowTheLocalizedNote(FxRobot robot) {
        robot.interact(() -> {
            details = PortDetails.empty();
            show();
        });

        assertEquals("Dependencies", title().getText());
        assertEquals("0", count().getText());
        assertEquals(1, chips().getChildren().size());
        Label note = assertInstanceOf(Label.class, chips().getChildren().get(0));
        assertEquals("No dependencies reported.", note.getText());
        assertTrue(note.getStyleClass().contains("section-note"));
        assertFalse(chips().getChildren().stream()
                .anyMatch(child -> child instanceof Labeled labeled
                        && "\u00B7".equals(labeled.getText())),
                "an empty list has no stray separator");
    }

    @Test
    void longDependencyListIsCappedAndCounted(FxRobot robot) {
        List<String> many = new ArrayList<>();
        for (int i = 0; i < 150; i++) {
            many.add("dep" + i);
        }
        robot.interact(() -> {
            details = new PortDetails(new PortInfo("", ""),
                    new PortDependencies(List.of(), many), List.of(), List.of(), List.of());
            show();
        });

        assertEquals("150", count().getText());
        assertEquals(201, chips().getChildren().size(),
                "100 links, 99 separators, a separator and the +50 note");
        Label more = assertInstanceOf(Label.class,
                chips().getChildren().get(chips().getChildren().size() - 1));
        assertEquals("+50 more", more.getText());
    }

    @Test
    void dependentsKeepTheirLinks(FxRobot robot) {
        Label title = (Label) inspector.lookup("#inspectorDependentsTitle");
        Label count = (Label) inspector.lookup("#inspectorDependentsCount");
        assertEquals("Required By", title.getText());
        assertTrue(title.getStyleClass().contains("inspector-section-title"));
        assertEquals("2", count.getText());

        Hyperlink link = (Hyperlink) nameNode("#inspectorDependentsContent", "pkgconfig");
        assertTrue(link.getStyleClass().contains("dep-link"),
                "dependents use the plain dependency link, not a web-blue hyperlink");
        Label plain = (Label) nameNode("#inspectorDependentsContent", "cmake");
        assertTrue(plain.getStyleClass().contains("inspector-dependent-name"));

        robot.interact(link::fire);

        assertEquals(List.of("pkgconfig"), opened);
    }

    private Label title() {
        return (Label) inspector.lookup("#inspectorDependenciesTitle");
    }

    private Label count() {
        return (Label) inspector.lookup("#inspectorDependenciesCount");
    }

    private FlowPane chips() {
        return (FlowPane) inspector.lookup("#inspectorDependenciesContent");
    }

    private Labeled chip(String name) {
        for (Node child : chips().getChildren()) {
            if (child instanceof Labeled labeled && name.equals(labeled.getText())) {
                return labeled;
            }
        }
        throw new AssertionError("no chip for " + name);
    }

    private Labeled nameNode(String contentSelector, String name) {
        VBox content = (VBox) inspector.lookup(contentSelector);
        for (Node child : content.getChildren()) {
            if (child instanceof javafx.scene.layout.HBox line) {
                for (Node node : line.getChildren()) {
                    if (node instanceof Labeled labeled && name.equals(labeled.getText())) {
                        return labeled;
                    }
                }
            }
        }
        throw new AssertionError("no row for " + name + " in " + contentSelector);
    }

    private record RecordingActions(List<String> opened) implements PortInspector.Actions {

        @Override
        public void openUrl(String url) {
        }

        @Override
        public void applyVariants(String portName, List<String> added, List<String> removed) {
        }

        @Override
        public void activateVersion(String portName, String version) {
        }

        @Override
        public void uninstallVersion(String portName, String version) {
        }

        @Override
        public void upgrade(String portName) {
        }

        @Override
        public void selectGroup(String group, String choice) {
        }

        @Override
        public void openPort(String portName) {
            opened.add(portName);
        }
    }
}
