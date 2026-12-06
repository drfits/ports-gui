package com.drfits.ports.portsgui.core;

import java.util.List;

/**
 * One confirmed install-style operation: the port, its resolved version, the full checked variant
 * selection, the variant delta, the exact argv, and the localized dialog title. No JavaFX types,
 * so wording, argv and the dialog copy are unit tested without a display.
 *
 * <p>The selection and the delta are one immutable snapshot taken from the inspector checkboxes,
 * and {@link #argv()} is built from the same delta, so the summary shown to the user and the
 * command that runs cannot drift apart.
 *
 * <p>Until #42 shipped an install preview, the two reachable flows were a variant change on an
 * installed build ({@code port install}) and installing a pre-fetched newer version
 * ({@code port upgrade}, which installs and activates it).
 */
public record InstallRequest(String name, String version, List<String> selection,
                             VariantTokens variants, List<String> argv, String title,
                             boolean variantChange) {

    public InstallRequest {
        name = name == null ? "" : name.strip();
        version = version == null ? "" : version.strip();
        selection = List.copyOf(VariantTokens.selection(selection));
        variants = variants == null ? VariantTokens.empty() : variants;
        argv = argv == null ? List.of() : List.copyOf(argv);
        title = title == null ? "" : title;
    }

    /** {@code port install <name> +a -b} – changes variants of an installed port. */
    public static InstallRequest install(String name, String version, VariantTokens variants,
                                         List<String> selection, Messages messages) {
        return build(MacPortsCommands.installWithVariants(name, variants.added(),
                        variants.removed()),
                name, version, variants, selection, "dialog.operation.variants.title", true,
                messages);
    }

    /**
     * {@code port install <name> +a -b} – explicit install from the Search preview. Same argv as
     * an installed-port variant change, but its own progress title.
     */
    public static InstallRequest installPreview(String name, String version,
                                                VariantTokens variants, List<String> selection,
                                                Messages messages) {
        return build(MacPortsCommands.installWithVariants(name, variants.added(),
                        variants.removed()),
                name, version, variants, selection, "dialog.operation.install.title", false,
                messages);
    }

    /** {@code port upgrade <name> +a -b} – installs and activates the resolved newer version. */
    public static InstallRequest upgrade(String name, String version, VariantTokens variants,
                                         List<String> selection, Messages messages) {
        return build(MacPortsCommands.upgradeWithVariants(name, variants.added(),
                        variants.removed()),
                name, version, variants, selection, "dialog.operation.install.title", false,
                messages);
    }

    private static InstallRequest build(List<String> argv, String name, String version,
                                        VariantTokens variants, List<String> selection,
                                        String dialogTitleKey, boolean variantChange,
                                        Messages messages) {
        Messages resolved = messages == null ? Messages.english() : messages;
        String safeName = name == null ? "" : name.strip();
        String safeVersion = version == null ? "" : version.strip();
        return new InstallRequest(safeName, safeVersion, selection, variants, argv,
                resolved.t(dialogTitleKey, safeName), variantChange);
    }

    /** {@code name @baseVersion} – the one place the build is named in the dialog. */
    public String buildLine() {
        return BuildLine.of(name, version);
    }

    /** {@code sudo /opt/local/bin/port install <name> +a -b} exactly as it will run. */
    public String commandLine(String executable) {
        String path = executable == null || executable.isBlank() ? "port" : executable.strip();
        StringBuilder command = new StringBuilder("sudo ").append(path);
        for (String argument : argv) {
            command.append(' ').append(argument);
        }
        return command.toString();
    }

    /** Localizable dialog title; stays correct when the locale changes while the card is open. */
    public MessageRef dialogTitleRef() {
        return MessageRef.of(variantChange ? "dialog.operation.variants.title"
                : "dialog.operation.install.title", name);
    }

    /** Localizable progress/window title for this request; follows the command family. */
    public MessageRef titleRef() {
        boolean upgrade = !argv.isEmpty() && "upgrade".equals(argv.get(0));
        return upgrade
                ? MessageRef.of("operation.install", name, version)
                : MessageRef.of("operation.applyVariants", name);
    }
}
