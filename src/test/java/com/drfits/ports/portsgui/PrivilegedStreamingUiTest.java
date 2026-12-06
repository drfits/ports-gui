package com.drfits.ports.portsgui;

import com.drfits.ports.portsgui.backend.PortsGateway;
import com.drfits.ports.portsgui.backend.RunResult;
import com.drfits.ports.portsgui.backend.RunningProcess;
import com.drfits.ports.portsgui.core.MacPortsStatus;
import com.drfits.ports.portsgui.core.InstallPreview;
import com.drfits.ports.portsgui.core.PortDetails;
import com.drfits.ports.portsgui.core.PortEntry;
import com.drfits.ports.portsgui.core.PortSearchHit;
import com.drfits.ports.portsgui.core.SelectGroup;
import javafx.geometry.Orientation;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.ScrollBar;
import javafx.scene.control.TableView;
import javafx.scene.control.CheckBox;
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
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Busy dialog: indeterminate progress, status text, batched live lines and the bounded log. */
@ExtendWith(ApplicationExtension.class)
class PrivilegedStreamingUiTest {

    private Path home;
    private AppContext context;
    private StreamingGateway gateway;
    private Stage stage;

    @Start
    void start(Stage stage) throws IOException {
        this.stage = stage;
        home = Files.createTempDirectory("ports-gui-stream");
        gateway = new StreamingGateway();
        context = UiTestSupport.show(stage, home, UiTestSupport.PORTS_VIEW, gateway);
    }

    @AfterEach
    void tearDown() {
        gateway.finish(1);
        context.close();
        UiTestSupport.deleteRecursively(home);
    }

    @Test
    void busyDialogShowsProgressStatusAndLiveLinesThenKeepsTheResult(FxRobot robot)
            throws Exception {
        startUpdateAll(robot);

        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> robot.lookup("#operationProgress").tryQuery().isPresent());
        ProgressBar progress = robot.lookup("#operationProgress").queryAs(ProgressBar.class);
        Label title = robot.lookup("#operationTitle").queryAs(Label.class);
        Label status = robot.lookup("#operationStatus").queryAs(Label.class);
        assertTrue(progress.isIndeterminate(), "busy progress has no percentage yet");
        assertFalse(status.getText().isBlank(), "the dialog states what is running");
        assertNotEquals(title.getText(), status.getText(),
                "the subtitle is a status, not a copy of the title");
        assertFalse(status.getText().contains(title.getText()),
                "the subtitle does not repeat the title");

        gateway.emit("--->  Updating zlib");
        ListView<String> log = logOf(robot);
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> log.getItems().contains("--->  Updating zlib"));
        assertTrue(log.getItems().contains("--->  Updating zlib"),
                "lines must reach the dialog before completion");

        gateway.finish(0);
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> progress.getProgress() == 1.0);
        assertTrue(robot.lookup("#operationLog").tryQuery().isPresent(),
                "the window keeps the log after success");
        assertTrue(robot.lookup("#operationStatus").tryQuery().isPresent());
        Label badge = robot.lookup("#operationBadge").queryAs(Label.class);
        assertEquals("Completed", badge.getText());
        assertTrue(robot.lookup("#operationPrimary").queryAs(javafx.scene.control.Button.class)
                .isVisible(), "Done is offered");
    }

    @Test
    void logShowsAtMostOneBatchAfterABurst(FxRobot robot) throws Exception {
        startUpdateAll(robot);
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> robot.lookup("#operationLog").tryQuery().isPresent());
        ListView<String> log = logOf(robot);

        // Emitting inside one FX interact keeps the 250 ms flush timer from ticking mid-burst,
        // so the batch-size assertion is deterministic.
        robot.interact(() -> {
            for (int i = 0; i < 1501; i++) {
                gateway.emit("line-" + i);
            }
        });

        WaitForAsyncUtils.waitFor(10, TimeUnit.SECONDS, () -> {
            List<String> items = log.getItems();
            return !items.isEmpty() && items.get(items.size() - 1).equals("line-1500");
        });
        WaitForAsyncUtils.waitForFxEvents();

        assertTrue(log.getItems().size() <= 100,
                "one flush appends at most one batch, got " + log.getItems().size());
        assertEquals("line-1500", log.getItems().get(log.getItems().size() - 1));
    }

    @Test
    void logKeepsTheNewestLinesAcrossWaves(FxRobot robot) throws Exception {
        startUpdateAll(robot);
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> robot.lookup("#operationLog").tryQuery().isPresent());
        ListView<String> log = logOf(robot);

        for (int wave = 0; wave < 6; wave++) {
            int base = wave * 120;
            // The wave is emitted in one FX interact, so no flush can tick inside it: each wave
            // drains once and contributes exactly the newest 100 lines.
            robot.interact(() -> {
                for (int i = 0; i < 120; i++) {
                    gateway.emit("line-" + (base + i));
                }
            });
            int last = base + 119;
            WaitForAsyncUtils.waitFor(10, TimeUnit.SECONDS, () -> {
                List<String> items = log.getItems();
                return !items.isEmpty()
                        && items.get(items.size() - 1).equals("line-" + last);
            });
        }
        WaitForAsyncUtils.waitForFxEvents();

        // Six waves of 120 lines each render one 100-line batch per wave; the 5 000-line cap is
        // not reached, so every rendered batch stays in the view.
        assertEquals(600, log.getItems().size(), "the rolling buffer keeps every rendered batch");
        assertEquals("line-20", log.getItems().get(0),
                "the oldest rendered line is the first line of the first batch");
        assertEquals("line-719", log.getItems().get(599));
    }

    @Test
    void sheetLogStaysFixedWhileTheMainWindowResizes(FxRobot robot) throws Exception {
        startUpdateAll(robot);
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> robot.lookup("#operationLog").tryQuery().isPresent());
        ListView<String> log = logOf(robot);

        layout(robot, log);
        double height = log.getHeight();
        assertEquals(168, height, 1.0, "the log keeps its prototype height");
        assertEquals(Double.MAX_VALUE, log.getMaxWidth());

        robot.interact(() -> stage.setWidth(1100));
        layout(robot, log);
        assertEquals(168, log.getHeight(), 1.0, "a wider window never grows the log");

        robot.interact(() -> stage.setWidth(560));
        layout(robot, log);
        assertEquals(168, log.getHeight(), 1.0, "the sheet shrinks without touching the log");
        assertEquals(1, robot.lookup("#operationSheet").queryAll().size(),
                "still one in-window sheet");
    }

    @Test
    void followToggleControlsAutoScroll(FxRobot robot) throws Exception {
        startUpdateAll(robot);
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> robot.lookup("#operationLog").tryQuery().isPresent());
        ListView<String> log = logOf(robot);

        robot.interact(() -> {
            for (int i = 0; i < 100; i++) {
                gateway.emit("line-" + i);
            }
        });
        WaitForAsyncUtils.waitFor(10, TimeUnit.SECONDS, () -> {
            List<String> items = log.getItems();
            return !items.isEmpty() && items.get(items.size() - 1).equals("line-99");
        });
        layout(robot, log);

        ScrollBar bar = verticalBar(log);
        assertTrue(bar.getMax() > 0, "100 lines overflow the viewport");

        robot.clickOn("#operationFollow");
        assertFalse(robot.lookup("#operationFollow").queryAs(CheckBox.class).isSelected(),
                "the toggle stops following");
        robot.interact(() -> log.scrollTo(0));
        layout(robot, log);
        double topValue = bar.getValue();
        assertTrue(topValue <= 0.001, "scrolled to the top, value=" + topValue);

        robot.interact(() -> gateway.emit("line-100"));
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> log.getItems().contains("line-100"));
        layout(robot, log);
        assertEquals(topValue, bar.getValue(), 0.001,
                "reading at the top must not be yanked to the tail");
        assertTrue(bar.getValue() <= 0.001, "the view stays at the top");

        robot.clickOn("#operationFollow");
        assertTrue(robot.lookup("#operationFollow").queryAs(CheckBox.class).isSelected(),
                "the toggle resumes following and pins the tail");

        robot.interact(() -> {
            log.scrollTo(log.getItems().size() - 1);
            // scrollTo alone leaves the bar a row short of its maximum; pin it so the test
            // represents a user who dragged the thumb all the way down.
            bar.setValue(bar.getMax());
        });
        layout(robot, log);
        assertTrue(bar.getValue() >= bar.getMax() - 0.001,
                "scrolled to the tail, value=" + bar.getValue() + " max=" + bar.getMax());

        robot.interact(() -> gateway.emit("line-101"));
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> log.getItems().contains("line-101"));
        layout(robot, log);
        assertEquals("line-101", log.getItems().get(log.getItems().size() - 1));
        assertTrue(bar.getValue() >= bar.getMax() - 0.001,
                "a view at the bottom stays pinned to the newest line, value="
                        + bar.getValue() + " max=" + bar.getMax());
    }

    @Test
    void pendingOverflowDropsOldestLinesAndKeepsTheDialogBounded(FxRobot robot) throws Exception {
        startUpdateAll(robot);
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> robot.lookup("#operationLog").tryQuery().isPresent());
        ListView<String> log = logOf(robot);

        int total = 6_000;
        // One FX interact: the 5 000-line pending deque overflows before any flush can drain it.
        robot.interact(() -> {
            for (int i = 0; i < total; i++) {
                gateway.emit("line-" + i);
            }
        });

        WaitForAsyncUtils.waitFor(10, TimeUnit.SECONDS, () -> {
            List<String> items = log.getItems();
            return !items.isEmpty()
                    && items.get(items.size() - 1).equals("line-" + (total - 1));
        });
        WaitForAsyncUtils.waitForFxEvents();

        assertTrue(log.getItems().size() <= 500,
                "the dialog stays bounded, got " + log.getItems().size());
        assertEquals("line-" + (total - 1),
                log.getItems().get(log.getItems().size() - 1));
    }

    private static void layout(FxRobot robot, ListView<String> log) {
        robot.interact(() -> {
            log.getScene().getRoot().applyCss();
            log.getScene().getRoot().layout();
        });
        WaitForAsyncUtils.waitForFxEvents();
    }

    private static ScrollBar verticalBar(ListView<String> log) {
        for (Node node : log.lookupAll(".scroll-bar")) {
            if (node instanceof ScrollBar bar && bar.getOrientation() == Orientation.VERTICAL) {
                return bar;
            }
        }
        throw new AssertionError("the log has no vertical scrollbar");
    }

    private static ListView<String> logOf(FxRobot robot) {
        @SuppressWarnings("unchecked")
        ListView<String> log = (ListView<String>) robot.lookup("#operationLog")
                .queryAs(ListView.class);
        return log;
    }

    private void startUpdateAll(FxRobot robot) throws Exception {
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> {
            TableView<?> table = robot.lookup("#portsTable").tryQuery()
                    .map(node -> (TableView<?>) node)
                    .orElse(null);
            return table != null && table.getItems().size() == 2
                    && !robot.lookup("#updateAllButton").queryAs(Button.class)
                            .isDisabled();
        });
        UiTestSupport.confirmUpdateAll(robot, false);
    }

    /** Standard fixture data; the privileged run is held open so the dialog stays busy. */
    private static final class StreamingGateway implements PortsGateway {

        private final FakePortsGateway delegate = FakePortsGateway.standard();
        private final CompletableFuture<RunResult> completion = new CompletableFuture<>();
        private volatile Consumer<String> sink;

        @Override
        public CompletableFuture<MacPortsStatus> status() {
            return delegate.status();
        }

        @Override
        public CompletableFuture<List<PortEntry>> installed(boolean requestedOnly) {
            return delegate.installed(requestedOnly);
        }

        @Override
        public CompletableFuture<Map<String, String>> outdated() {
            return delegate.outdated();
        }

        @Override
        public CompletableFuture<PortDetails> details(String name) {
            return delegate.details(name);
        }

        @Override
        public CompletableFuture<InstallPreview> preview(String name) {
            return delegate.preview(name);
        }

        @Override
        public CompletableFuture<List<SelectGroup>> selectGroups() {
            return delegate.selectGroups();
        }

        @Override
        public CompletableFuture<List<PortSearchHit>> search(String term) {
            return delegate.search(term);
        }

        @Override
        public CompletableFuture<Set<String>> leaves() {
            return delegate.leaves();
        }

        @Override
        public CompletableFuture<RunningProcess> startPrivileged(List<List<String>> commands,
                                                                 Consumer<String> sink) {
            this.sink = sink;
            return CompletableFuture.completedFuture(new RunningProcess() {
                @Override
                public CompletableFuture<RunResult> completion() {
                    return completion;
                }

                @Override
                public void cancel() {
                    // the test owns completion
                }
            });
        }

        private void emit(String line) {
            sink.accept(line);
        }

        private void finish(int exitCode) {
            completion.complete(new RunResult(exitCode, false, false));
        }
    }
}
