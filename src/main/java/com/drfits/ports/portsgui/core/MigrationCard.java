package com.drfits.ports.portsgui.core;

import java.nio.file.Path;

/**
 * Pure presentation model for the Guard migration card (#76). Maps the existing MacPorts status
 * and host environment onto a state plus locale keys; never touches JavaFX, processes or files, so
 * the copy stays unit-testable without a toolkit.
 */
public record MigrationCard(State state, String macPortsVersion, String hostOs, String arch,
                            String prefix) {

    public enum State {
        OK,
        REQUIRED,
        UNKNOWN
    }

    /** Longest raw value rendered; a hostile or corrupt input can never grow the card. */
    public static final int MAX_VALUE = 64;

    private static final String UNKNOWN_SUFFIX = ".unknown";

    public MigrationCard {
        state = state == null ? State.UNKNOWN : state;
        macPortsVersion = capped(macPortsVersion);
        hostOs = capped(hostOs);
        arch = capped(arch);
        prefix = capped(prefix);
    }

    /**
     * A missing or failed MacPorts probe is {@link State#UNKNOWN}: the card never invents a version,
     * a prefix or a compatible verdict.
     */
    public static MigrationCard of(MacPortsStatus status, InstallEnvironment environment,
                                   boolean migrationRequired) {
        InstallEnvironment host = environment == null
                ? new InstallEnvironment("", "")
                : environment;
        String version = "";
        String prefix = "";
        boolean available = false;
        if (status instanceof MacPortsStatus.Available ready) {
            version = ready.version();
            prefix = prefixOf(ready.executable());
            available = true;
        }
        State state = !available
                ? State.UNKNOWN
                : migrationRequired ? State.REQUIRED : State.OK;
        return new MigrationCard(state, version, host.osVersion(), host.arch(), prefix);
    }

    /** Base prefix of an executable such as {@code /opt/local/bin/port} → {@code /opt/local}. */
    public static String prefixOf(Path executable) {
        if (executable == null) {
            return "";
        }
        Path bin = executable.getParent();
        if (bin == null) {
            return "";
        }
        Path prefix = bin.getParent();
        return prefix == null ? bin.toString() : prefix.toString();
    }

    public String explanationKey() {
        return "guard.migration.explanation" + suffix();
    }

    private String suffix() {
        return switch (state) {
            case OK -> ".ok";
            case REQUIRED -> ".required";
            case UNKNOWN -> UNKNOWN_SUFFIX;
        };
    }

    private static String capped(String value) {
        if (value == null) {
            return "";
        }
        String text = value.strip();
        if (text.length() <= MAX_VALUE) {
            return text;
        }
        return text.substring(0, MAX_VALUE - 1) + "…";
    }
}
