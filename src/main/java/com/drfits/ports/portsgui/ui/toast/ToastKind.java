package com.drfits.ports.portsgui.ui.toast;

/** Visual variant of a toast; the name maps to a CSS class and an Ikonli Feather icon. */
public enum ToastKind {
    SUCCESS("success"),
    WARNING("warn"),
    ERROR("error"),
    INFO("info"),
    SPINNER("spinner");

    private final String styleClass;

    ToastKind(String styleClass) {
        this.styleClass = styleClass;
    }

    /** CSS class appended to {@code .toast}; matches the prototype naming ({@code warn}). */
    public String styleClass() {
        return styleClass;
    }
}
