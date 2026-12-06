package com.drfits.ports.portsgui.ui.ports;

import com.drfits.ports.portsgui.core.PortDependencies;
import com.drfits.ports.portsgui.core.PortDetails;
import com.drfits.ports.portsgui.core.PortEntry;
import com.drfits.ports.portsgui.core.PortInfo;
import com.drfits.ports.portsgui.core.PortVariant;
import com.drfits.ports.portsgui.ui.I18n;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.testfx.api.FxRobot;
import org.testfx.framework.junit5.ApplicationExtension;
import org.testfx.framework.junit5.Start;

import java.util.List;
import java.util.Locale;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Feature 65: live variant count, mono +name rows and the empty note. */
@ExtendWith(ApplicationExtension.class)
class PortInspectorVariantsTest {

    private PortInspector inspector;

    @Start
    void start(Stage stage) {
        I18n i18n = new I18n(Locale.ENGLISH);
        SimpleBooleanProperty idle = new SimpleBooleanProperty(false);
        inspector = new PortInspector(new NoActions(), idle, idle, i18n);
        stage.setScene(new Scene(inspector, 360, 720));
        stage.show();
        show(List.of(new PortVariant("universal", "", true),
                new PortVariant("x11", "", false)));
    }

    @Test
    void countAndNotesFollowSelectionAndVariantlessPorts(FxRobot robot) {
        assertEquals("1 of 2 active", count().getText());
        assertTrue(((CheckBox) inspector.lookup("#variant-universal")).isSelected());
        assertEquals("+universal", ((Label) inspector.lookup(".variant-name")).getText());

        robot.interact(((CheckBox) inspector.lookup("#variant-x11"))::fire);
        assertEquals("2 of 2 active", count().getText());

        robot.interact(() -> show(List.of()));
        assertEquals("0 of 0 active", count().getText());
        assertTrue(note("This port has no configurable variants."));
    }

    private void show(List<PortVariant> variants) {
        PortDetails details = new PortDetails(new PortInfo("", ""),
                new PortDependencies(List.of(), List.of()), variants, List.of(), List.of());
        inspector.show(new PortRow(new PortEntry("zlib", "1.3.1_0+universal", true), null),
                details, Set.of(), List.of(), null);
    }

    private Label count() {
        return (Label) inspector.lookup("#inspectorVariantsCount");
    }

    private boolean note(String text) {
        VBox box = (VBox) inspector.lookup("#inspectorVariants");
        return box.getChildren().stream().anyMatch(child -> child instanceof Label label
                && text.equals(label.getText()));
    }

    private static final class NoActions implements PortInspector.Actions {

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
    }
}
