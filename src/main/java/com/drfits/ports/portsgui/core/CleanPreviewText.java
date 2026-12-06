package com.drfits.ports.portsgui.core;

/**
 * JavaFX-free wording for the Clean confirmation cards. Kept in {@code core} so the exact
 * compact rows can be unit tested without loading JavaFX.
 */
public final class CleanPreviewText {

    /** Shipped distfiles path; prefix resolution ({@code PrefixLayout}) is not part of this sheet. */
    public static final String DISTFILES_DIR = "/opt/local/var/macports/distfiles";

    private CleanPreviewText() {
    }

    /** One inactive-archive row: {@code port @version}, with the size rendered separately. */
    public static String buildRowName(InactiveBuild build, Messages messages) {
        return messages.t("dialog.clean.buildRow", build.port(), build.version());
    }

    public static String buildRowSize(InactiveBuild build) {
        return ByteSizes.formatCompact(build.bytes());
    }

    /** {@code 802 files in /opt/local/…}: one format string keeps the locale word order. */
    public static String distfilesPath(int fileCount, Messages messages) {
        return messages.t("dialog.clean.distfilesPath", files(fileCount, messages), DISTFILES_DIR);
    }

    public static String files(int count, Messages messages) {
        String key = count == 1 ? "dialog.clean.files.one" : "dialog.clean.files.other";
        return messages.t(key, count);
    }
}
