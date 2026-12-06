package com.drfits.ports.portsgui.core;

import java.util.ArrayList;
import java.util.List;

/**
 * Estimated cost of installing or upgrading one port. Used by the inspector to warn about a
 * source build before the user starts a long operation.
 */
public record BuildCost(boolean heavy, boolean customVariants, List<String> heavyTools,
                        int missingBuildCount, int missingTotal) {

    private static final int EXPLANATION_LIMIT = 300;

    public BuildCost {
        heavyTools = heavyTools == null ? List.of() : List.copyOf(heavyTools);
    }

    /** Short label for a badge next to the port name. */
    public String badgeLabel() {
        return badgeLabel(Messages.english());
    }

    public String badgeLabel(Messages messages) {
        return heavy
                ? messages.t("build.heavy")
                : messages.t("build.fast");
    }

    /** Human-readable reason, deterministic and bounded in length. */
    public String explanation() {
        return explanation(Messages.english());
    }

    public String explanation(Messages messages) {
        if (!heavy) {
            return messages.t("build.fastExplanation");
        }
        List<String> parts = new ArrayList<>();
        if (customVariants) {
            parts.add(messages.t("build.customVariants"));
        }
        if (!heavyTools.isEmpty()) {
            parts.add(messages.t("build.heavyTools", String.join(", ", heavyTools)));
        } else if (missingBuildCount > 15) {
            parts.add(messages.t("build.missingDeps", missingBuildCount, missingTotal));
        }
        if (parts.isEmpty()) {
            parts.add(messages.t("build.sourceOnly"));
        }
        String text = String.join(" ", parts);
        return text.length() <= EXPLANATION_LIMIT
                ? text
                : text.substring(0, EXPLANATION_LIMIT - 1) + "…";
    }
}
