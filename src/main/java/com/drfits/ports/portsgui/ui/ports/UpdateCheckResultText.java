package com.drfits.ports.portsgui.ui.ports;

import com.drfits.ports.portsgui.ui.I18n;
import com.drfits.ports.portsgui.ui.toast.ToastKind;

import java.util.Map;
import java.util.Objects;
import java.util.SortedSet;
import java.util.TreeSet;

/**
 * Named result of one Check for Updates run (#117): the outdated map keys are {@code name@version},
 * so the message lists distinct port names alphabetically, names at most three and reports the
 * total. Zero names reads as success; any update reads as a warning. Pure; FX-free.
 */
public final class UpdateCheckResultText {

    /** One toast payload: localized text and the icon/colour variant that fits it. */
    public record Result(String text, ToastKind kind) {
    }

    private static final int NAMED_LIMIT = 3;

    private UpdateCheckResultText() {
    }

    public static Result message(I18n i18n, Map<String, String> updates) {
        Objects.requireNonNull(i18n, "i18n");
        SortedSet<String> names = new TreeSet<>();
        if (updates != null) {
            for (String key : updates.keySet()) {
                String name = nameOf(key);
                if (!name.isBlank()) {
                    names.add(name);
                }
            }
        }
        if (names.isEmpty()) {
            return new Result(i18n.t("toast.upToDate"), ToastKind.SUCCESS);
        }
        String listed = firstNames(names);
        return names.size() <= NAMED_LIMIT
                ? new Result(i18n.t("toast.updatesAvailable", names.size(), listed),
                        ToastKind.WARNING)
                : new Result(i18n.t("toast.updatesAvailableMore", names.size(), listed,
                        names.size() - NAMED_LIMIT), ToastKind.WARNING);
    }

    private static String nameOf(String key) {
        if (key == null) {
            return "";
        }
        int at = key.indexOf('@');
        return (at < 0 ? key : key.substring(0, at)).strip();
    }

    /** Joins the first {@link #NAMED_LIMIT} names without building another collection. */
    private static String firstNames(SortedSet<String> names) {
        StringBuilder out = new StringBuilder();
        int taken = 0;
        for (String name : names) {
            if (taken == NAMED_LIMIT) {
                break;
            }
            if (taken > 0) {
                out.append(", ");
            }
            out.append(name);
            taken++;
        }
        return out.toString();
    }
}
