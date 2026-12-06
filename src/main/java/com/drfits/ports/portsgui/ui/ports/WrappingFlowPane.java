package com.drfits.ports.portsgui.ui.ports;

import javafx.scene.layout.FlowPane;

/**
 * FlowPane whose minimum height is its wrapped height at the allocated width (#94). Plain
 * FlowPane reports the single-row height as its minimum, which lets a VBox squeeze a wrapped
 * toolbar below its content and paint children outside the toolbar.
 */
public class WrappingFlowPane extends FlowPane {

    @Override
    protected double computeMinHeight(double width) {
        double basis = width > 0 ? width : getWidth();
        return basis > 0 ? prefHeight(basis) : super.computeMinHeight(width);
    }
}
