package com.drfits.ports.portsgui.ui.ports;

import com.drfits.ports.portsgui.core.PortEntry;
import com.drfits.ports.portsgui.ui.I18n;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.stage.Stage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.testfx.api.FxRobot;
import org.testfx.framework.junit5.ApplicationExtension;
import org.testfx.framework.junit5.Start;

import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** The inspector error line follows the current locale; no English literal is cached. */
@ExtendWith(ApplicationExtension.class)
class PortInspectorLocalizationTest {

    private PortInspector inspector;
    private I18n i18n;

    @Start
    void start(Stage stage) {
        i18n = new I18n(Locale.ENGLISH);
        SimpleBooleanProperty busy = new SimpleBooleanProperty(false);
        inspector = new PortInspector(new NoActions(), busy, busy, i18n);
        stage.setScene(new Scene(inspector, 360, 540));
        stage.show();
    }

    @Test
    void blankErrorRendersTheLocalizedDefaultAcrossASwitch(FxRobot robot) {
        PortRow row = new PortRow(new PortEntry("zlib", "1.3.1_0", true), null);

        robot.interact(() -> {
            inspector.showError(row, "");
            assertEquals("Could not read port details.", errorText());
            i18n.setLocale(Locale.GERMAN);
            inspector.retranslate();
            assertEquals("Portdetails konnten nicht gelesen werden.", errorText());
        });
    }

    @Test
    void emptyStateIsLocalizedAcrossASwitch(FxRobot robot) {
        robot.interact(() -> {
            inspector.showEmpty();
            assertEquals("Select a port", emptyText());
            assertEquals("Pick a row to inspect installed builds, variants, dependencies and "
                    + "Homebrew conflicts.", emptyDetail());
            i18n.setLocale(Locale.GERMAN);
            inspector.retranslate();
            assertEquals("Port auswählen", emptyText());
        });
    }

    private String emptyText() {
        Label title = (Label) inspector.lookup("#inspectorEmptyTitle");
        return title == null ? "" : title.getText();
    }

    private String emptyDetail() {
        Label text = (Label) inspector.lookup("#inspectorEmptyText");
        return text == null ? "" : text.getText();
    }

    private String errorText() {
        Label error = (Label) inspector.lookup("#inspectorError");
        return error == null ? "" : error.getText();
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
