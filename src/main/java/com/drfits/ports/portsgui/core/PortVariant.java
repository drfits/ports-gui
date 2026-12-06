package com.drfits.ports.portsgui.core;

/**
 * One build variant of a port. {@code defaultVariant} is true only when MacPorts marks it
 * with {@code [+]}; optional variants without a marker are not selected by default.
 */
public record PortVariant(String name, String description, boolean defaultVariant) {

    public PortVariant {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("variant name must not be blank");
        }
        name = name.strip();
        description = description == null ? "" : description.strip();
    }
}
