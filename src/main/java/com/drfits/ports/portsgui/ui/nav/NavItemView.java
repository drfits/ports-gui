package com.drfits.ports.portsgui.ui.nav;

import com.drfits.ports.portsgui.ui.Icons;
import com.drfits.ports.portsgui.ui.badges.Badge;
import com.drfits.ports.portsgui.ui.badges.ShortcutChip;
import javafx.beans.binding.BooleanBinding;
import javafx.beans.binding.Bindings;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ReadOnlyIntegerProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.value.ObservableBooleanValue;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Label;
import javafx.scene.control.OverrunStyle;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;

/**
 * One sidebar row (#54): the FXML {@link Button} renders an icon, the title, a spacer, the shortcut
 * chip and the optional live counter as its graphic. {@code Button.text} stays in sync with the
 * title so text lookups, accessibility and the existing localization tests keep one value. FX thread
 * only; no static state.
 */
public final class NavItemView {

    private final Button button;
    private final Label title = new Label();
    private final Label count;
    /** Collapsed rail: the icon alone carries the row; the tooltip names it. */
    private final BooleanProperty compact = new SimpleBooleanProperty(this, "compact", false);

    private NavItemView(Button button, Label count) {
        this.button = button;
        this.count = count;
    }

    /** Wraps an FXML button, replacing its graphic with the full nav row. */
    public static NavItemView wrap(Button button, NavDestination destination) {
        NavItemView view = new NavItemView(button,
                destination.countTone() == null ? null : Badge.of("", destination.countTone()));
        HBox row = new HBox(9);
        row.getStyleClass().add("nav-row");
        row.alignmentProperty().bind(Bindings.when(view.compact)
                .then(Pos.CENTER).otherwise(Pos.CENTER_LEFT));
        row.getChildren().add(Icons.of(destination.icon()));
        row.getChildren().get(0).getStyleClass().add("nav-icon");

        view.title.getStyleClass().add("nav-title");
        view.title.setMinWidth(0);
        view.title.visibleProperty().bind(view.compact.not());
        view.title.managedProperty().bind(view.compact.not());
        view.title.setTextOverrun(OverrunStyle.ELLIPSIS);
        HBox.setHgrow(view.title, Priority.ALWAYS);
        row.getChildren().add(view.title);

        if (destination.chip() != null) {
            Label chip = ShortcutChip.of(destination.chip());
            chip.setId(destination.id() + "Chip");
            chip.getStyleClass().add("nav-chip");
            chip.visibleProperty().bind(view.compact.not());
            chip.managedProperty().bind(view.compact.not());
            row.getChildren().add(chip);
        }
        if (view.count != null) {
            view.count.setId(destination.id() + "Count");
            view.count.getStyleClass().add("nav-count");
            view.count.setAccessibleText("");
            row.getChildren().add(view.count);
        }

        button.setGraphic(row);
        button.setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
        button.setAlignment(Pos.CENTER_LEFT);
        button.setMaxWidth(Double.MAX_VALUE);
        return view;
    }

    public Button button() {
        return button;
    }

    /** Sets the visible title and mirrors it into {@code Button.text}; blank hides nothing. */
    public void setTitle(String text) {
        String value = text == null ? "" : text;
        button.setText(value);
        title.setText(value);
    }

    /** True when the row renders as an icon-only rail entry. */
    public void setCompact(boolean value) {
        compact.set(value);
    }

    /** Follows the shell sidebar: expanded shows the full row, collapsed the icon rail. */
    public void bindExpanded(ObservableBooleanValue expanded) {
        compact.bind(Bindings.not(expanded));
    }

    /** Live counter node, or {@code null} for items without one. */
    public Label countBadge() {
        return count;
    }

    /** Binds the counter text and hides/unmanages it at zero or the unknown sentinel. */
    public void bindCount(ReadOnlyIntegerProperty source) {
        if (count == null) {
            return;
        }
        count.textProperty().bind(source.asString());
        BooleanBinding visible = source.greaterThan(0).and(compact.not());
        count.visibleProperty().bind(visible);
        count.managedProperty().bind(visible);
    }
}
