package com.drfits.ports.portsgui.core;

import java.nio.file.Path;

/**
 * Result of probing the {@code port} executable. The shell renders the label
 * verbatim, so an unknown or broken installation never looks like a success.
 */
public sealed interface MacPortsStatus {

    String label();

    /** Localized label; the no-argument form stays the English contract for pure callers. */
    default String label(Messages messages) {
        return label();
    }

    record Checking() implements MacPortsStatus {

        @Override
        public String label() {
            return "checking…";
        }

        @Override
        public String label(Messages messages) {
            return messages == null ? label() : messages.t("status.checking");
        }
    }

    record Available(String version, Path executable) implements MacPortsStatus {

        @Override
        public String label() {
            return version;
        }
    }

    record NotFound() implements MacPortsStatus {

        @Override
        public String label() {
            return "not found";
        }

        @Override
        public String label(Messages messages) {
            return messages == null ? label() : messages.t("status.notFound");
        }
    }

    record Failed(String message) implements MacPortsStatus {

        @Override
        public String label() {
            return "error: " + message;
        }

        @Override
        public String label(Messages messages) {
            return messages == null ? label() : messages.t("status.error", message);
        }
    }
}
