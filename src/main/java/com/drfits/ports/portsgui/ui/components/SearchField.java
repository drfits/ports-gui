package com.drfits.ports.portsgui.ui.components;

import com.drfits.ports.portsgui.ui.Icons;
import javafx.beans.property.StringProperty;
import javafx.css.PseudoClass;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import org.kordamp.ikonli.feather.Feather;

/**
 * Shared search control (#124): a magnifier, a transparent input, a reserved 16 px busy slot and an
 * 18 px clear button that appears only while text is present. Clear empties the field and refocuses
 * it; Escape clears and consumes only when the field has text, so the shell's Escape chain still
 * works on an empty field.
 *
 * <p>The component holds no filtering state: callers bind to {@link #textProperty()} exactly as
 * they did with the bare {@link TextField} this replaces.</p>
 */
public final class SearchField extends HBox {

    private static final PseudoClass FOCUS_WITHIN = PseudoClass.getPseudoClass("focus-within");
    private static final double BUSY_SLOT_SIZE = 16;

    private final Label icon = new Label();
    private final TextField input = new TextField();
    private final Button clear = new Button();
    private final StackPane busySlot = new StackPane();
    private final ProgressIndicator busy = new ProgressIndicator();

    public SearchField() {
        getStyleClass().add("search-field");
        setSpacing(6);
        setAlignment(Pos.CENTER_LEFT);
        setMinWidth(0);

        icon.getStyleClass().add("search-icon");
        icon.setGraphic(Icons.of(Feather.SEARCH));
        icon.setFocusTraversable(false);

        input.getStyleClass().add("search-input");
        input.setMinWidth(0);
        input.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(input, Priority.ALWAYS);
        input.focusedProperty().addListener(
                (obs, old, focused) -> pseudoClassStateChanged(FOCUS_WITHIN, focused));
        input.addEventFilter(KeyEvent.KEY_PRESSED, this::onKeyPressed);

        clear.getStyleClass().add("search-clear");
        clear.setGraphic(Icons.of(Feather.X_CIRCLE));
        clear.setMinSize(18, 18);
        clear.setPrefSize(18, 18);
        clear.setMaxSize(18, 18);
        clear.setFocusTraversable(false);
        clear.setOnAction(event -> {
            input.clear();
            input.requestFocus();
        });
        clear.visibleProperty().bind(input.textProperty().isEmpty().not());
        clear.managedProperty().bind(clear.visibleProperty());

        // The slot stays managed for its whole life; only the spinner's visibility toggles, so a
        // search never reflows the field, the clear control or the toolbar neighbours (AC7).
        busySlot.setMinSize(BUSY_SLOT_SIZE, BUSY_SLOT_SIZE);
        busySlot.setPrefSize(BUSY_SLOT_SIZE, BUSY_SLOT_SIZE);
        busySlot.setMaxSize(BUSY_SLOT_SIZE, BUSY_SLOT_SIZE);
        busySlot.setAlignment(Pos.CENTER);
        busy.setId("searchBusy");
        busy.getStyleClass().add("search-busy");
        busy.setMinSize(13, 13);
        busy.setPrefSize(13, 13);
        busy.setMaxSize(13, 13);
        busy.setVisible(false);
        busySlot.getChildren().add(busy);

        getChildren().setAll(icon, input, busySlot, clear);
    }

    /** Inner text control; callers keep their ids and bind their own listeners. */
    public TextField textField() {
        return input;
    }

    public StringProperty textProperty() {
        return input.textProperty();
    }

    /** Test and accessibility id for the inner input, e.g. {@code filterField}. */
    public void setInputId(String id) {
        input.setId(id);
    }

    public void setPromptText(String prompt) {
        input.setPromptText(prompt);
        // The prompt disappears once the user types, so it cannot double as the accessible name:
        // keep the same localized string as a stable name for VoiceOver (#131).
        input.setAccessibleText(prompt);
    }

    /** Accessible text and tooltip of the clear affordance, localized by the caller. */
    public void setClearText(String text) {
        clear.setAccessibleText(text);
        clear.setTooltip(text == null || text.isBlank() ? null : new Tooltip(text));
    }

    /** Shows or hides the in-field spinner without ever unmanaging its reserved 16 px slot. */
    public void setBusy(boolean busy) {
        this.busy.setVisible(busy);
    }

    /** Focuses the input and selects its text, so typing replaces the previous query. */
    public void focusAndSelect() {
        input.requestFocus();
        input.selectAll();
    }

    /** Empties the input without moving focus. */
    public void clear() {
        input.clear();
    }

    private void onKeyPressed(KeyEvent event) {
        if (event.getCode() == KeyCode.ESCAPE && !input.getText().isEmpty()) {
            input.clear();
            event.consume();
        }
    }
}
