package com.drfits.ports.portsgui.ui;

import com.drfits.ports.portsgui.config.Theme;
import com.drfits.ports.portsgui.core.MacPortsStatus;
import com.drfits.ports.portsgui.core.Messages;
import com.drfits.ports.portsgui.core.OsPlatform;
import com.drfits.ports.portsgui.core.PrefixLayout;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Properties;

/**
 * About dialog copy and snapshot model. Pure: no JavaFX, no process, no MacPorts call, one small
 * classpath read for the version fallback. Values come from the cached startup status and the JVM
 * system properties, so opening About never starts a CLI on any thread; a missing value renders the
 * localized unknown state instead of a guessed default (#84).
 */
public final class AboutModel {

    public static final String APP_NAME = "Ports GUI";
    public static final String REPOSITORY = "https://github.com/drfits/ports-gui";
    public static final String FALLBACK_VERSION = "dev";
    public static final String APPLE_SILICON = "Apple silicon";
    public static final String INTEL = "Intel";

    private static final String POM_PROPERTIES =
            "META-INF/maven/com.drfits.ports/ports-gui/pom.properties";
    private static final int MAX_ERROR_LENGTH = 160;
    private static final String PREFIX_SLOT = "{1}";

    /**
     * One prototype metadata row. The value is split into render segments so the MacPorts prefix
     * can carry the mono token while each locale keeps its own word order.
     */
    public record Row(String label, String value, String mono, String tail) {

        public Row(String label, String value) {
            this(label, value, "", "");
        }

        /** Exact concatenation: the template's own spacing lives in {@link #value}. */
        public String text() {
            return value + mono + tail;
        }
    }

    /**
     * Render-ready snapshot taken once, when the dialog opens. Rows keep the prototype order:
     * MacPorts, System, Theme.
     */
    public record Info(String title, String closeLabel, String name, String version,
                       String versionLine, List<Row> rows, String note, String copyright,
                       String repositoryLabel) {
    }

    private AboutModel() {
    }

    public static Info capture(MacPortsStatus status, OsPlatform platform, Properties props,
                               Theme theme) {
        return capture(Messages.english(), status, platform, props, theme);
    }

    public static Info capture(Messages messages, MacPortsStatus status, OsPlatform platform,
                               Properties props, Theme theme) {
        String version = currentVersion();
        List<Row> rows = List.of(
                macPortsRow(messages, status),
                new Row(messages.t("about.row.system"), systemText(messages, platform, props)),
                new Row(messages.t("about.row.theme"), themeText(messages, theme)));
        return new Info(messages.t("about.title", APP_NAME), messages.t("about.close"),
                APP_NAME, version, messages.t("about.version", version), rows,
                messages.t("about.note"), messages.t("about.copyright"),
                messages.t("about.repository"));
    }

    /** Manifest version, then the classpath {@code pom.properties}, then {@code dev}. */
    public static String currentVersion() {
        Package owner = AboutModel.class.getPackage();
        String implementation = owner == null ? null : owner.getImplementationVersion();
        return resolveVersion(implementation, loadPomProperties());
    }

    static String resolveVersion(String implementationVersion, Properties pomProperties) {
        if (implementationVersion != null && !implementationVersion.isBlank()) {
            return implementationVersion.strip();
        }
        String fallback = pomProperties == null ? null : pomProperties.getProperty("version");
        return fallback == null || fallback.isBlank() ? FALLBACK_VERSION : fallback.strip();
    }

    static String macPortsText(MacPortsStatus status) {
        return macPortsText(Messages.english(), status);
    }

    /** One prototype row: {@code <version> at <prefix>}, each side honest about a missing value. */
    static String macPortsText(Messages messages, MacPortsStatus status) {
        return macPortsRow(messages, status).text();
    }

    /**
     * MacPorts row with the prefix split into the mono segment. The localized template keeps its
     * own word order: everything before {@code {1}} is the head, everything after it the tail.
     */
    static Row macPortsRow(Messages messages, MacPortsStatus status) {
        String label = messages.t("about.row.macPorts");
        String template = messages.t("about.macPortsValue");
        int slot = template.indexOf(PREFIX_SLOT);
        if (status instanceof MacPortsStatus.Available available && slot >= 0) {
            Optional<String> detected = detectedPrefix(available.executable());
            if (detected.isPresent()) {
                String head = messages.format(template.substring(0, slot),
                        text(available.version(), messages.t("about.unknown")));
                if (!head.isEmpty()) {
                    return new Row(label, head, detected.get(),
                            template.substring(slot + PREFIX_SLOT.length()));
                }
            }
        }
        return new Row(label, plainMacPortsText(messages, status));
    }

    private static String plainMacPortsText(Messages messages, MacPortsStatus status) {
        String unknown = messages.t("about.unknown");
        if (status instanceof MacPortsStatus.Available available) {
            return messages.t("about.macPortsValue", text(available.version(), unknown),
                    detectedPrefix(available.executable()).orElse(unknown));
        }
        if (status instanceof MacPortsStatus.NotFound) {
            return messages.t("about.notInstalled");
        }
        if (status instanceof MacPortsStatus.Failed failed) {
            return messages.t("about.error", oneLine(messages, failed.message()));
        }
        return status == null ? messages.t("about.checking") : status.label(messages);
    }

    /** Prefix comes from the detected executable, never from a hard-coded {@code /opt/local}. */
    static Optional<String> detectedPrefix(Path executable) {
        return PrefixLayout.fromExecutable(executable)
                .map(layout -> layout.prefix().toString());
    }

    static String systemText(OsPlatform platform, Properties props) {
        return systemText(Messages.english(), platform, props);
    }

    /** {@code macOS 15.2 · Apple silicon}; an absent or unrecognised value stays explicit. */
    static String systemText(Messages messages, OsPlatform platform, Properties props) {
        String name = switch (platform == null ? OsPlatform.LINUX : platform) {
            case MAC -> "macOS";
            case LINUX -> "Linux";
            case WINDOWS -> "Windows";
        };
        return messages.t("about.systemValue", name, versionText(messages, props),
                architectureText(messages, props));
    }

    /** The resolved shipped label: {@code SYSTEM} and {@code null} render the effective light one. */
    static String themeText(Messages messages, Theme theme) {
        return messages.t(theme == Theme.DARK
                ? "settings.appearance.dark" : "settings.appearance.light");
    }

    private static String versionText(Messages messages, Properties props) {
        String value = raw(props, "os.version");
        if (value.isEmpty()) {
            return messages.t("about.unknown");
        }
        return value.matches("\\d+(\\.\\d+)+\\.0") ? value.substring(0, value.length() - 2) : value;
    }

    private static String architectureText(Messages messages, Properties props) {
        String value = raw(props, "os.arch");
        if (value.isEmpty()) {
            return messages.t("about.unknown");
        }
        return switch (value.toLowerCase(Locale.ROOT)) {
            case "aarch64", "arm64" -> APPLE_SILICON;
            case "x86_64", "amd64" -> INTEL;
            default -> value;
        };
    }

    private static String raw(Properties props, String key) {
        String value = props == null ? null : props.getProperty(key);
        return value == null ? "" : value.strip();
    }

    private static String text(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value.strip();
    }

    /** One line, non-empty and length-bounded, so a failure can never stretch the dialog. */
    private static String oneLine(Messages messages, String message) {
        String flat = message == null ? "" : message.replace('\r', ' ').replace('\n', ' ').strip();
        if (flat.isEmpty()) {
            return messages.t("about.unknown");
        }
        return flat.length() <= MAX_ERROR_LENGTH
                ? flat
                : flat.substring(0, MAX_ERROR_LENGTH) + "…";
    }

    private static Properties loadPomProperties() {
        Properties properties = new Properties();
        try (InputStream stream = AboutModel.class.getClassLoader()
                .getResourceAsStream(POM_PROPERTIES)) {
            if (stream != null) {
                properties.load(stream);
            }
        } catch (IOException | RuntimeException ignored) {
            // Missing or unreadable descriptor: resolveVersion falls back to `dev`.
        }
        return properties;
    }
}
