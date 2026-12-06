package com.drfits.ports.portsgui.ui.badges;

import javafx.scene.control.Label;

/**
 * Label-based keyboard shortcut chips (#52): the small mono hint shown next to a menu item, a
 * navigation row or a toolbar action.
 *
 * <p>Chips are muted by default and brighter when the row is highlighted. The text is caller data;
 * the shortcut glyphs are the only literals here because they are key caps, not natural language.
 * The {@code shortcut-chip} class is kept from the #46 Copy Port Name chip, so one primitive serves
 * both the context menu and the new consumers (#54, #56, #57, #63, #74, #77, #82).</p>
 */
public final class ShortcutChip {

    public static final String CMD_1 = "⌘1";
    public static final String CMD_2 = "⌘2";
    public static final String CMD_3 = "⌘3";
    public static final String CMD_COMMA = "⌘,";
    public static final String CMD_F = "⌘F";
    public static final String SHIFT_CMD_R = "⇧⌘R";
    public static final String CMD_C = "⌘C";

    private ShortcutChip() {
    }

    /** Builds a muted chip. */
    public static Label of(String text) {
        return of(text, false);
    }

    /** Builds a chip, brighter on a highlighted row when {@code highlighted} is true. */
    public static Label of(String text, boolean highlighted) {
        Label chip = new Label(text == null ? "" : text);
        chip.getStyleClass().add("shortcut-chip");
        chip.setAccessibleText(chip.getText());
        chip.setMinWidth(0);
        setHighlighted(chip, highlighted);
        return chip;
    }

    /** Toggles the brighter variant on an existing chip; safe to call on any label. */
    public static void setHighlighted(Label chip, boolean highlighted) {
        chip.getStyleClass().remove("shortcut-chip-highlight");
        if (highlighted) {
            chip.getStyleClass().add("shortcut-chip-highlight");
        }
    }
}
