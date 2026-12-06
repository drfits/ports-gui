package com.drfits.ports.portsgui;

import javafx.scene.control.Button;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.stage.Stage;
import javafx.event.Event;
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
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** AC8: one SearchField in the Installed filter and the Search view. */
@ExtendWith(ApplicationExtension.class)
class SearchFieldUiTest {

    private Path home;
    private AppContext context;
    private Stage stage;

    @Start
    void start(Stage stage) throws IOException {
        this.stage = stage;
        home = Files.createTempDirectory("ports-gui-search-field");
        context = UiTestSupport.show(stage, home, UiTestSupport.PORTS_VIEW,
                FakePortsGateway.standard());
    }

    @AfterEach
    void tearDown() {
        context.close();
        UiTestSupport.deleteRecursively(home);
    }

    @Test
    void installedFilterCarriesAStableAccessibleName(FxRobot robot) throws Exception {
        TextField input = robot.lookup("#filterField").queryAs(TextField.class);

        assertEquals("Filter installed ports", UiTestSupport.onFx(input::getAccessibleText),
                "the prompt disappears while typing, so it cannot double as the name");
    }

    @Test
    void installedFilterClearsWithTheButtonAndEscape(FxRobot robot) throws Exception {
        awaitRows(robot);
        TextField input = robot.lookup("#filterField").queryAs(TextField.class);
        Button clear = robot.lookup(".search-clear").queryAs(Button.class);
        assertFalse(UiTestSupport.onFx(clear::isVisible), "clear hides on an empty field");
        assertEquals("Clear search", UiTestSupport.onFx(clear::getAccessibleText));

        robot.interact(() -> input.setText("zlib"));
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> clear.isVisible());
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> table(robot).getItems().size() == 1);

        robot.interact(clear::fire);
        assertEquals("", UiTestSupport.onFx(input::getText));
        assertFalse(UiTestSupport.onFx(clear::isVisible));
        assertTrue(UiTestSupport.onFx(input::isFocused), "clear refocuses the input");

        robot.interact(() -> input.setText("zlib"));
        robot.interact(() -> Event.fireEvent(input, new KeyEvent(KeyEvent.KEY_PRESSED, "",
                "", KeyCode.ESCAPE, false, false, false, false)));
        assertEquals("", UiTestSupport.onFx(input::getText), "Esc clears the field");
        assertTrue(UiTestSupport.onFx(input::isFocused));
    }

    @Test
    void searchViewUsesTheSameComponentAndAccessibleClearText(FxRobot robot) throws Exception {
        robot.interact(() -> {
            context.close();
            context = UiTestSupport.show(stage, home, UiTestSupport.SEARCH_VIEW,
                    FakePortsGateway.standard());
        });
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> robot.lookup("#queryField").tryQuery().isPresent());

        TextField input = robot.lookup("#queryField").queryAs(TextField.class);
        assertEquals("Search ports, descriptions or categories…",
                UiTestSupport.onFx(input::getPromptText));
        Button clear = robot.lookup(".search-clear").queryAs(Button.class);
        assertEquals("Clear search", UiTestSupport.onFx(clear::getAccessibleText));
        assertFalse(UiTestSupport.onFx(clear::isVisible));

        robot.interact(() -> input.setText("ffmpeg"));
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> clear.isVisible());
    }

    private static void awaitRows(FxRobot robot) throws Exception {
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () ->
                table(robot) != null && table(robot).getItems().size() == 2);
    }

    private static TableView<?> table(FxRobot robot) {
        return robot.lookup("#portsTable").tryQuery()
                .map(node -> (TableView<?>) node)
                .orElse(null);
    }
}
