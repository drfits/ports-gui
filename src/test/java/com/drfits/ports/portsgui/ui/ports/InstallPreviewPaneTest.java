package com.drfits.ports.portsgui.ui.ports;

import com.drfits.ports.portsgui.core.InstallEnvironment;
import com.drfits.ports.portsgui.core.InstallPreview;
import com.drfits.ports.portsgui.core.OsPlatform;
import com.drfits.ports.portsgui.core.PortDependencies;
import com.drfits.ports.portsgui.core.PortDetails;
import com.drfits.ports.portsgui.core.PortEntry;
import com.drfits.ports.portsgui.core.PortInfo;
import com.drfits.ports.portsgui.core.PortVariant;
import com.drfits.ports.portsgui.ui.I18n;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.stage.Stage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.testfx.api.FxRobot;
import org.testfx.api.FxRobot;
import org.testfx.framework.junit5.ApplicationExtension;
import org.testfx.framework.junit5.Start;

import java.util.List;
import java.util.Locale;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Install-preview rendering, banner states and the variant-to-argv handoff. */
@ExtendWith(ApplicationExtension.class)
class InstallPreviewPaneTest {

    private InstallPreviewPane pane;
    private RecordingActions actions;

    @Start
    void start(Stage stage) {
        actions = new RecordingActions();
        pane = new InstallPreviewPane(actions, new SimpleBooleanProperty(false),
                new I18n(Locale.ENGLISH),
                new InstallEnvironment("15.2", "aarch64"), OsPlatform.MAC);
        stage.setScene(new Scene(pane, 360, 720));
        stage.show();
    }

    @Test
    void fastPreviewShowsCompatibleBannerSystemAndDefaults(FxRobot robot) {
        robot.interact(() -> show(preview(false, List.of(), List.of(
                new PortVariant("universal", "universal binary", true),
                new PortVariant("x11", "X11 support", false)))));

        assertEquals("libpng", label("#installPreviewName").getText());
        Label version = label("#installPreviewVersion");
        robot.interact(() -> {
            pane.applyCss();
            pane.layout();
        });
        assertFalse(version.getStyleClass().contains("badge"));
        assertTrue(version.getBackground() == null
                        || version.getBackground().getFills().stream()
                                .allMatch(fill -> fill.getFill() == javafx.scene.paint.Color.TRANSPARENT),
                "no capsule surface behind the version");
        assertTrue(version.getWidth() > 0);
        assertEquals(version.prefWidth(-1), version.getWidth(), 1.0,
                "the version is sized to its content");
        assertEquals("Not installed", label("#installPreviewStatus").getText());
        assertEquals("Fast binary install", label("#installPreviewBuildBadge").getText());
        assertTrue(label("#installPreviewBuildExplanation").getText().contains("~15–40 s"));
        assertTrue(label("#installPreviewSystem").getText().contains("macOS 15.2 · arm64"));
        assertTrue(label("#installPreviewCompatibility").isVisible());
        assertEquals("Compatible", label("#installPreviewCompatibility").getText());
        Label latest = label("#installPreviewLatest");
        assertEquals("1.6.44", latest.getText());
        assertFalse(latest.isWrapText(), "mono package value stays single-line");
        assertEquals(javafx.scene.control.OverrunStyle.CENTER_ELLIPSIS,
                latest.getTextOverrun());
        CheckBox universal = (CheckBox) node("#installPreviewVariant-universal");
        assertTrue(universal.isSelected());
        assertFalse(((CheckBox) node("#installPreviewVariant-x11")).isSelected());
    }

    @Test
    void headerShowsTheLongDescriptionWithTheSummaryAsFallback(FxRobot robot) {
        String longText = "libpng is the official PNG reference library.\n\n"
                + "It supports most of the PNG specification.";
        robot.interact(() -> show(previewWithDescription("PNG library", longText)));

        Label description = label("#installPreviewDescription");
        assertEquals(longText, description.getText());
        assertTrue(description.getStyleClass().contains("port-description"));
        assertTrue(description.isWrapText());

        robot.interact(() -> show(previewWithDescription("PNG library", "")));
        assertEquals("PNG library", label("#installPreviewDescription").getText());
    }

    @Test
    void selectedAndClearedDefaultVariantsBecomeArguments(FxRobot robot) {
        robot.interact(() -> show(preview(false, List.of(), List.of(
                new PortVariant("universal", "universal binary", true),
                new PortVariant("x11", "X11 support", false)))));

        robot.interact(() -> ((Button) node("#installPreviewInstall")).fire());
        assertEquals(List.of("universal"), actions.added);
        assertEquals(List.of(), actions.removed);

        CheckBox universal = (CheckBox) node("#installPreviewVariant-universal");
        CheckBox x11 = (CheckBox) node("#installPreviewVariant-x11");
        robot.interact(() -> {
            universal.setSelected(false);
            x11.setSelected(true);
        });
        robot.interact(() -> ((Button) node("#installPreviewInstall")).fire());

        assertEquals(List.of("x11"), actions.added);
        assertEquals(List.of("universal"), actions.removed);
        assertEquals("libpng", actions.name);
    }

    @Test
    void missingHeavyBuildToolsTurnTheBannerIntoASourceWarning(FxRobot robot) {
        robot.interact(() -> show(preview(false, List.of("cmake", "pkgconfig"), List.of())));

        assertEquals("Heavy source build • ~20–50 min",
                label("#installPreviewBuildBadge").getText());
        assertTrue(label("#installPreviewBuildExplanation").getText().contains("Xcode"));
        assertTrue(node("#installPreviewBuildBanner").getStyleClass()
                .contains("build-banner-heavy"));
    }

    @Test
    void installedPreviewOffersShowInInstalledAndReadOnlyVariants(FxRobot robot) {
        InstallPreview installed = preview(true, List.of(), List.of(
                new PortVariant("universal", "universal binary", true)));
        robot.interact(() -> show(installed));

        assertEquals("Installed", label("#installPreviewStatus").getText());
        assertTrue(label("#installPreviewInstalledHint").getText().contains("1.3.1_0"));
        assertNull(pane.lookup("#installPreviewInstall"));
        assertTrue(((CheckBox) node("#installPreviewVariant-universal")).isDisabled());

        robot.interact(() -> ((Button) node("#installPreviewShowInstalled")).fire());
        assertEquals("libpng", actions.shown);
    }

    @Test
    void selectedVariantsReachTheInstallRequestWithoutVariantSyntaxInTheView(FxRobot robot) {
        robot.interact(() -> show(preview(false, List.of(), List.of(
                new PortVariant("universal", "universal binary", true),
                new PortVariant("x11", "X11 support", false)))));

        CheckBox universal = (CheckBox) node("#installPreviewVariant-universal");
        CheckBox x11 = (CheckBox) node("#installPreviewVariant-x11");
        robot.interact(() -> {
            universal.setSelected(false);
            x11.setSelected(true);
        });
        robot.interact(() -> ((Button) node("#installPreviewInstall")).fire());

        assertEquals(List.of("x11"), actions.added);
        assertEquals(List.of("universal"), actions.removed);
        for (javafx.scene.Node node : pane.lookupAll(".label")) {
            if (node instanceof Label label && label.getText() != null) {
                assertFalse(label.getText().contains("+variant"),
                        "the +variant syntax stays out of the visible pane");
            }
        }
    }

    @Test
    void installCopyNamesThePasswordAndApprovalOnly(FxRobot robot) {
        robot.interact(() -> show(preview(false, List.of(), List.of())));

        assertEquals("macOS will ask for an administrator password before installing.",
                label("#installPreviewInstallNote").getText());
        assertEquals("Requires administrator approval.",
                label("#installPreviewPrivilegedHint").getText());
        assertNull(pane.lookup(".variant-note"));
    }

    @Test
    void backAndCloseDismissWithoutCancelling(FxRobot robot) {
        robot.interact(() -> show(preview(false, List.of(), List.of())));

        robot.interact(() -> ((Button) node("#installPreviewBack")).fire());
        assertTrue(actions.dismissed);
        assertFalse(actions.cancelled);

        robot.interact(() -> ((Button) node("#installPreviewClose")).fire());
        assertTrue(actions.dismissed);
        assertFalse(actions.cancelled);
    }

    @Test
    void cancelButtonClosesWithoutInstalling(FxRobot robot) {
        robot.interact(() -> show(preview(false, List.of(), List.of())));

        robot.interact(() -> ((Button) node("#installPreviewCancel")).fire());

        assertTrue(actions.cancelled);
        assertNull(actions.name);
    }

    private void show(InstallPreview preview) {
        pane.show(preview, Set.of());
    }

    private InstallPreview preview(boolean installed, List<String> buildDeps,
                                   List<PortVariant> variants) {
        List<PortEntry> versions = installed
                ? List.of(new PortEntry("libpng", "1.3.1_0", true))
                : List.of();
        return new InstallPreview("libpng", "1.6.44", List.of("graphics"),
                List.of("devans@macports.org devans"), List.of("darwin"),
                installed ? "1.2 MB" : "",
                new PortDetails(new PortInfo("https://www.libpng.org/", "PNG library", "libpng"),
                        new PortDependencies(buildDeps, List.of()), variants, List.of(), versions));
    }

    private InstallPreview previewWithDescription(String description, String longDescription) {
        return new InstallPreview("libpng", "1.6.44", List.of("graphics"),
                List.of("devans@macports.org devans"), List.of("darwin"), "",
                new PortDetails(
                        new PortInfo("", description, "libpng", List.of(), longDescription),
                        new PortDependencies(List.of(), List.of()), List.of(), List.of(),
                        List.of()));
    }

    private Label label(String selector) {
        return (Label) node(selector);
    }

    private javafx.scene.Node node(String selector) {
        javafx.scene.Node node = pane.lookup(selector);
        assertNotNull(node, selector);
        return node;
    }

    private static final class RecordingActions implements InstallPreviewPane.Actions {

        private String name;
        private List<String> added = List.of();
        private List<String> removed = List.of();
        private String shown;
        private boolean cancelled;
        private boolean dismissed;

        @Override
        public void openUrl(String url) {
            // not used
        }

        @Override
        public void install(String name, String version, List<String> added, List<String> removed,
                            List<String> selection) {
            this.name = name;
            this.added = List.copyOf(added);
            this.removed = List.copyOf(removed);
        }

        @Override
        public void cancel() {
            cancelled = true;
        }

        @Override
        public void dismissPreview() {
            dismissed = true;
        }

        @Override
        public void showInstalled(String portName) {
            shown = portName;
        }
    }
}
