package com.drfits.ports.portsgui.ui.badges;

import javafx.application.Platform;
import javafx.scene.control.Label;
import javafx.scene.control.OverrunStyle;
import javafx.scene.layout.Region;
import javafx.stage.Stage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.testfx.framework.junit5.ApplicationExtension;
import org.testfx.framework.junit5.Start;
import org.testfx.util.WaitForAsyncUtils;

import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Badge and chip factories (#52): classes, tones, dot, text and ellipsis. Toolkit needed for Label. */
@ExtendWith(ApplicationExtension.class)
class BadgeTest {

    @Start
    void start(Stage stage) {
        // Toolkit initialisation only; the factory assertions run without a scene.
    }

    @Test
    void everySemanticFactoryMapsToItsPrototypeTone() {
        assertTone("badge-success", () -> Badge.active("Active"));
        assertTone("badge-neutral", () -> Badge.inactive("Inactive"));
        assertTone("badge-warning", () -> Badge.updateAvailable("Update available"));
        assertTone("badge-success", () -> Badge.installed("Installed"));
        assertTone("badge-neutral", () -> Badge.notInstalled("Not installed"));
        assertTone("badge-accent", () -> Badge.myApp("My App"));
        assertTone("badge-neutral", () -> Badge.dependency("Dependency"));
        assertTone("badge-warning", () -> Badge.homebrew("Homebrew"));
        assertTone("badge-warning", () -> Badge.shadowed("Shadowed"));
        assertTone("badge-success", () -> Badge.macPortsWins("MacPorts wins"));
        assertTone("badge-new", () -> Badge.newBadge("New"));
        assertTone("badge-accent", () -> Badge.defaultMarker("Default"));
        assertTone("badge-accent", () -> Badge.category("Developer"));
        assertTone("badge-danger", () -> Badge.of("Broken", Badge.Tone.DANGER));
        assertEquals(List.of("badge", "badge-neutral", "badge-mono"),
                classes(fx(() -> Badge.version("3.15.1_0"))));
        assertEquals(6, Badge.Tone.values().length, "success, neutral, accent, warning, danger, new");
    }

    @Test
    void requestedBadgesCarryAFixedSixPixelDot() {
        for (Supplier<Label> factory : List.<Supplier<Label>>of(
                () -> Badge.active("Active"),
                () -> Badge.installed("Installed"),
                () -> Badge.updateAvailable("Update available"),
                () -> Badge.of("Active", Badge.Tone.SUCCESS, true))) {
            Region dot = (Region) fx(factory).getGraphic();
            assertNotNull(dot, "expected a status dot");
            assertTrue(dot.getStyleClass().contains("status-dot"));
            assertEquals(6, dot.getPrefWidth());
            assertEquals(6, dot.getPrefHeight());
        }
    }

    @Test
    void dotlessBadgesHaveNoGraphic() {
        assertNull(fx(() -> Badge.inactive("Inactive")).getGraphic());
        assertNull(fx(() -> Badge.dependency("Dependency")).getGraphic());
        assertNull(fx(() -> Badge.version("1.0")).getGraphic());
        assertNull(fx(() -> Badge.of("Active", Badge.Tone.SUCCESS)).getGraphic());
    }

    @Test
    void textStaysCallerDataAndIsAlsoTheAccessibleText() {
        Label badge = fx(() -> Badge.myApp("My App"));
        assertEquals("My App", badge.getText());
        assertEquals("My App", badge.getAccessibleText());
        Label empty = fx(() -> Badge.of(null, Badge.Tone.NEUTRAL));
        assertEquals("", empty.getText());
        assertEquals("", empty.getAccessibleText());
    }

    @Test
    void longLabelsEllipsizeInsteadOfBreakingLayout() {
        Label badge = fx(() -> Badge.category("A very long localized category label that truncates"));
        assertEquals(OverrunStyle.ELLIPSIS, badge.getTextOverrun());
        assertEquals(0, badge.getMinWidth());
        assertEquals(Double.MAX_VALUE, badge.getMaxWidth());
        assertFalse(badge.isWrapText());
    }

    @Test
    void shortcutChipsUseThePrototypeGlyphsAndMutedDefault() {
        assertEquals(List.of("⌘1", "⌘2", "⌘3", "⌘,", "⌘F", "⇧⌘R", "⌘C"), List.of(
                ShortcutChip.CMD_1, ShortcutChip.CMD_2, ShortcutChip.CMD_3,
                ShortcutChip.CMD_COMMA, ShortcutChip.CMD_F, ShortcutChip.SHIFT_CMD_R,
                ShortcutChip.CMD_C));
        Label muted = fx(() -> ShortcutChip.of(ShortcutChip.CMD_F));
        assertEquals(List.of("shortcut-chip"), classes(muted));
        assertEquals("⌘F", muted.getText());
        assertEquals("⌘F", muted.getAccessibleText());
        assertNull(fx(() -> ShortcutChip.of(null)).getGraphic());
        assertEquals("", fx(() -> ShortcutChip.of(null)).getText());
    }

    @Test
    void highlightToggleIsIdempotentAndReversible() {
        Label chip = fx(() -> ShortcutChip.of(ShortcutChip.CMD_C));
        fxRun(() -> ShortcutChip.setHighlighted(chip, true));
        fxRun(() -> ShortcutChip.setHighlighted(chip, true));
        assertEquals(1, chip.getStyleClass().stream()
                .filter("shortcut-chip-highlight"::equals).count(), "highlight is idempotent");
        fxRun(() -> ShortcutChip.setHighlighted(chip, false));
        assertFalse(chip.getStyleClass().contains("shortcut-chip-highlight"));
    }

    private static void assertTone(String tone, Supplier<Label> factory) {
        assertEquals(List.of("badge", tone), classes(fx(factory)));
    }

    private static <T> T fx(Supplier<T> supplier) {
        AtomicReference<T> ref = new AtomicReference<>();
        Platform.runLater(() -> ref.set(supplier.get()));
        WaitForAsyncUtils.waitForFxEvents();
        return ref.get();
    }

    private static void fxRun(Runnable action) {
        Platform.runLater(action);
        WaitForAsyncUtils.waitForFxEvents();
    }

    /** Style classes minus the implicit JavaFX {@code label} class. */
    private static List<String> classes(Label label) {
        return label.getStyleClass().stream().filter(c -> !"label".equals(c)).toList();
    }
}
