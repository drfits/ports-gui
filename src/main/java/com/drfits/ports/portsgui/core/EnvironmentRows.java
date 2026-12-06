package com.drfits.ports.portsgui.core;

import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;

/**
 * Pure projection of one {@link EnvironmentProbe.Snapshot} onto the six Guard Environment rows.
 *
 * <p>Every row carries a message key for its label and an already localized value. A row with no
 * data renders the explicit {@code not detected} state; a row with only one missing field renders
 * {@code unknown}. Nothing here reads a file, starts a process or touches the FX thread, so the
 * mapping is unit-tested with fixed snapshots and clocks.
 */
public final class EnvironmentRows {

    /** Fixed row count: macOS, MacPorts, Xcode CLT, PortIndex, Tcl, Shell. */
    public static final int ROW_COUNT = 6;

    public static final String LABEL_MAC_OS = "guard.env.row.macOs";
    public static final String LABEL_MAC_PORTS = "guard.env.row.macPorts";
    public static final String LABEL_XCODE = "guard.env.row.xcode";
    public static final String LABEL_PORT_INDEX = "guard.env.row.portIndex";
    public static final String LABEL_TCL = "guard.env.row.tcl";
    public static final String LABEL_SHELL = "guard.env.row.shell";

    static final String UNKNOWN = "guard.env.unknown";
    static final String NOT_DETECTED = "guard.env.notDetected";
    static final String SOURCE_RSYNC = "guard.env.source.rsync";
    static final String SOURCE_TREE = "guard.env.source.tree";
    static final String SEPARATOR = " · ";

    /** One renderable row: localized label key, localized value text and mono eligibility. */
    public record Row(String labelKey, String value, boolean mono) {

        public Row {
            Objects.requireNonNull(labelKey, "labelKey");
            Objects.requireNonNull(value, "value");
        }
    }

    private EnvironmentRows() {
    }

    /** Maps the snapshot in fixed display order; never throws on an empty snapshot. */
    public static List<Row> of(EnvironmentProbe.Snapshot snapshot, Messages messages, Instant now) {
        Objects.requireNonNull(snapshot, "snapshot");
        Messages text = messages == null ? Messages.english() : messages;
        Instant current = now == null ? Instant.now() : now;
        return List.of(
                new Row(LABEL_MAC_OS, macOs(snapshot.macOs(), text), false),
                new Row(LABEL_MAC_PORTS, pair(snapshot.macPorts().version(),
                        snapshot.macPorts().prefix(), text), true),
                new Row(LABEL_XCODE, pair(snapshot.xcode().version(), snapshot.xcode().path(), text),
                        true),
                new Row(LABEL_PORT_INDEX, portIndex(snapshot.portIndex(), text, current), false),
                new Row(LABEL_TCL, single(snapshot.tcl().version(), text), true),
                new Row(LABEL_SHELL, shell(snapshot.shell(), text), true));
    }

    private static String macOs(EnvironmentProbe.MacOs value, Messages text) {
        String name = present(value.name());
        String version = present(value.version());
        String architecture = present(value.architecture());
        if (name.isEmpty() && version.isEmpty() && architecture.isEmpty()) {
            return text.t(NOT_DETECTED);
        }
        String product = name + (name.isEmpty() || version.isEmpty() ? "" : " ") + version;
        return (product.isEmpty() ? text.t(UNKNOWN) : product) + SEPARATOR
                + (architecture.isEmpty() ? text.t(UNKNOWN) : architecture);
    }

    private static String pair(Optional<String> first, Optional<String> second, Messages text) {
        String left = present(first);
        String right = present(second);
        if (left.isEmpty() && right.isEmpty()) {
            return text.t(NOT_DETECTED);
        }
        return (left.isEmpty() ? text.t(UNKNOWN) : left) + SEPARATOR
                + (right.isEmpty() ? text.t(UNKNOWN) : right);
    }

    private static String single(Optional<String> value, Messages text) {
        String only = present(value);
        return only.isEmpty() ? text.t(NOT_DETECTED) : only;
    }

    private static String portIndex(EnvironmentProbe.PortIndex value, Messages text, Instant now) {
        if (value.modified().isEmpty()) {
            return text.t(NOT_DETECTED);
        }
        boolean stale = IndexSyncText.isOutdated(value.modified().get(), now);
        String age = GuardAge.of(value.modified().get(), now)
                .map(bucket -> bucket.render(text, stale))
                .orElse(text.t(UNKNOWN));
        return age + SEPARATOR + source(value.source(), text);
    }

    private static String source(PortIndexStamp.Source source, Messages text) {
        return switch (source) {
            case RSYNC_TARBALL -> text.t(SOURCE_RSYNC);
            case SOURCES_TREE -> text.t(SOURCE_TREE);
            case UNKNOWN -> text.t(UNKNOWN);
        };
    }

    private static String shell(EnvironmentProbe.Shell value, Messages text) {
        String path = present(value.path());
        String type = value.type()
                .map(shellType -> shellType.name().toLowerCase(Locale.ROOT))
                .orElse("");
        if (path.isEmpty() && type.isEmpty()) {
            return text.t(NOT_DETECTED);
        }
        return (path.isEmpty() ? text.t(UNKNOWN) : path) + SEPARATOR
                + (type.isEmpty() ? text.t(UNKNOWN) : type);
    }

    private static String present(Optional<String> value) {
        return value == null ? "" : value.map(String::strip).orElse("");
    }
}
