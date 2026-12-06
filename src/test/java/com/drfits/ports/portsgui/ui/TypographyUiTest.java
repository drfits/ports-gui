package com.drfits.ports.portsgui.ui;

import com.drfits.ports.portsgui.core.FontStack;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;
import javafx.scene.text.Font;
import javafx.stage.Stage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.testfx.api.FxRobot;
import org.testfx.framework.junit5.ApplicationExtension;
import org.testfx.framework.junit5.Start;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

/** Resolved families reach the scene: UI text sans, technical classes mono, never proportional mono. */
@ExtendWith(ApplicationExtension.class)
class TypographyUiTest {

    private VBox root;

    @Start
    void start(Stage stage) {
        root = new VBox();
        Scene scene = new Scene(root, 1000, 660);
        AppStylesheet.install(scene);
        stage.setScene(scene);
        stage.show();
    }

    @Test
    void technicalClassesResolveToTheMonoFamily(FxRobot robot) {
        String[] actual = new String[6];
        robot.interact(() -> {
            FontStack.Families families = Typography.families();
            Label version = new Label("2.12.7");
            version.getStyleClass().add("side-version-value");
            Label chip = new Label("qBittorrent");
            chip.getStyleClass().add("badge-mono");
            TextArea console = new TextArea();
            console.getStyleClass().add("operation-log");
            TextField path = new TextField();
            path.getStyleClass().add("settings-path-field");
            Label plain = new Label("Installed");
            root.getChildren().addAll(version, chip, console, path, plain);
            root.applyCss();
            actual[0] = families.mono();
            actual[1] = version.getFont().getFamily();
            actual[2] = console.getFont().getFamily();
            actual[3] = path.getFont().getFamily();
            actual[5] = chip.getFont().getFamily();
            // The native UI alias resolves to the System face, so compare rendered families.
            actual[4] = Font.font(families.ui(), 12.5).getFamily();
            assertEquals(actual[4], plain.getFont().getFamily(),
                    "body label renders in the resolved UI face");
            assertFalse(actual[4].equals(actual[0]), "UI and mono faces must differ");
        });

        assertEquals(actual[0], actual[1], "version label is mono");
        assertEquals(actual[0], actual[2], "console is mono");
        assertEquals(actual[0], actual[3], "path field is mono");
        assertEquals(actual[0], actual[5], "mono chip is mono");
        assertFalse("System".equals(actual[0]) && !"System".equals(actual[4]),
                "mono must never fall back to the proportional system face");
    }
}
