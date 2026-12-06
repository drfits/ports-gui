package com.drfits.ports.portsgui.ui.ports;

import com.drfits.ports.portsgui.core.MyAppsProfile;
import com.drfits.ports.portsgui.ui.I18n;
import com.drfits.ports.portsgui.ui.components.ModalRelay;
import com.drfits.ports.portsgui.ui.components.ModalShell;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;

import java.util.List;
import java.util.Objects;

/**
 * Read-only My Apps error, rebuilt on the shared modal shell (#88, #106, #108, #123): one title per
 * {@link MyAppsProfile.Problem}, the next step as one 12 px muted lead and a single neutral
 * {@code Close} – no accent action, no OK, no path, no retry. The card is built at mount in the
 * active locale, so a locale switch never shows a stale string. Escape, Return, the backdrop and
 * Close all dismiss. FX thread only.
 */
final class ProfileErrorDialog {

    /** 480 card − 2×24 padding: the wrapping width for the lead. */
    private static final double CONTENT_WIDTH = 432;

    private ProfileErrorDialog() {
    }

    /** Mounts the card for a list that could not be read; a rejected mount shows nothing. */
    static void show(ModalRelay modals, I18n i18n, MyAppsProfile.Problem problem) {
        Objects.requireNonNull(problem, "problem");
        mount(modals, i18n, titleKey(problem), i18n.t(detailKey(problem)));
    }

    /** Mounts the card for a failed installed-list compare; the root cause is the second sentence. */
    static void showCompareFailure(ModalRelay modals, I18n i18n, String rootCause) {
        String cause = rootCause == null ? "" : rootCause;
        mount(modals, i18n, "profile.error.title.compare",
                i18n.t("profile.error.detail.compare", cause));
    }

    private static void mount(ModalRelay modals, I18n i18n, String titleKey, String detailText) {
        Objects.requireNonNull(modals, "modals");
        Objects.requireNonNull(i18n, "i18n");

        ModalShell shell = new ModalShell("profileErrorModal", i18n.t(titleKey));
        shell.card().getStyleClass().addAll("dialog-card", "profile-error-card");

        Label detail = new Label(detailText);
        detail.setId("profileErrorText");
        detail.getStyleClass().add("sync-consent-what");
        detail.setWrapText(true);
        detail.setMaxWidth(CONTENT_WIDTH);

        VBox content = new VBox(detail);
        content.setId("profileErrorContent");
        shell.content(content);

        shell.actions(List.of(ModalShell.Action.secondary("profileErrorClose",
                i18n.t("dialog.close"), shell::dismiss, true)));
        if (!modals.show(shell)) {
            return;
        }
        shell.initialFocus(shell.lookup("#profileErrorClose"));
    }

    /** Title key for one problem; {@code NONE} is not an error and is rejected. */
    static String titleKey(MyAppsProfile.Problem problem) {
        return switch (requireProblem(problem)) {
            case UNREADABLE -> "profile.error.title.unreadable";
            case TOO_LARGE -> "profile.error.title.tooLarge";
            case EMPTY -> "profile.error.title.empty";
            case MALFORMED -> "profile.error.title.malformed";
            case NONE -> throw new IllegalArgumentException("NONE has no error card");
        };
    }

    /** Next-step key for one problem; {@code NONE} is not an error and is rejected. */
    static String detailKey(MyAppsProfile.Problem problem) {
        return switch (requireProblem(problem)) {
            case UNREADABLE -> "profile.error.detail.unreadable";
            case TOO_LARGE -> "profile.error.detail.tooLarge";
            case EMPTY -> "profile.error.detail.empty";
            case MALFORMED -> "profile.error.detail.malformed";
            case NONE -> throw new IllegalArgumentException("NONE has no error card");
        };
    }

    private static MyAppsProfile.Problem requireProblem(MyAppsProfile.Problem problem) {
        if (problem == null || problem == MyAppsProfile.Problem.NONE) {
            throw new IllegalArgumentException("no error card for " + problem);
        }
        return problem;
    }
}
