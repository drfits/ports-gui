package com.drfits.ports.portsgui.ui.ports;

import com.drfits.ports.portsgui.core.InstallRequest;
import com.drfits.ports.portsgui.core.Messages;
import com.drfits.ports.portsgui.core.VariantTokens;
import com.drfits.ports.portsgui.ui.I18n;
import com.drfits.ports.portsgui.ui.components.ModalHost;
import com.drfits.ports.portsgui.ui.components.ModalRelay;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.testfx.api.FxRobot;
import org.testfx.framework.junit5.ApplicationExtension;
import org.testfx.framework.junit5.Start;

import java.util.List;
import java.util.Locale;
import java.util.ResourceBundle;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The read-only summary: one build fact, sign badges and the exact mono command (#107, #119). */
@ExtendWith(ApplicationExtension.class)
class PortOperationDialogTest {

    private final I18n i18n = new I18n(Locale.ENGLISH);
    private final ModalRelay modals = new ModalRelay();
    private ModalHost host;

    @Start
    void start(Stage stage) {
        host = new ModalHost();
        stage.setScene(new Scene(new StackPane(new Label("host"), host), 700, 480));
        stage.show();
        modals.attach(host);
    }

    @Test
    void variantChangeShowsOneBuildFactSignChipsAndTheExactCommand(FxRobot robot) {
        InstallRequest request = InstallRequest.install("qBittorrent", "5.3.0_1+gui",
                VariantTokens.of(List.of("webui"), List.of("gui")),
                List.of("webui"), Messages.english());
        AtomicBoolean accepted = new AtomicBoolean();

        robot.interact(() -> PortOperationDialog.showInstall(modals, i18n, request,
                "/opt/local/bin/port", () -> accepted.set(true)));

        assertEquals("Apply Variants to qBittorrent",
                ((Label) host.lookup("#operationDialogTitle")).getText());
        assertFalse(((Label) host.lookup("#operationDialogSubtitle")).isVisible(),
                "access is a fact row, never a subtitle");
        assertEquals("Build", ((Label) host.lookup("#operationFactBuild")).getText());
        assertEquals("qBittorrent @5.3.0_1",
                ((Label) host.lookup("#operationFactBuildValue")).getText());
        assertEquals("Changed", ((Label) host.lookup("#operationFactChanged")).getText());
        FlowPane badges = (FlowPane) host.lookup("#operationVariantBadges");
        Label added = (Label) badges.getChildren().get(0);
        Label removed = (Label) badges.getChildren().get(1);
        assertEquals("+webui", added.getText());
        assertEquals("\u2212gui", removed.getText());
        assertTrue(added.getStyleClass().contains("badge-success"));
        assertTrue(removed.getStyleClass().contains("badge-neutral"),
                "removed variants are neutral; red is reserved for errors");
        assertTrue(added.getStyleClass().contains("mono"));
        assertEquals("Access", ((Label) host.lookup("#operationFactAccess")).getText());
        assertEquals(Messages.english().t("dialog.install.body"),
                ((Label) host.lookup("#operationFactAccessValue")).getText());
        assertEquals("Command", ((Label) host.lookup("#operationCommandLabel")).getText());
        assertEquals("sudo /opt/local/bin/port install qBittorrent +webui -gui",
                ((Label) host.lookup("#operationCommand")).getText());
        assertEquals("Apply Variants", ((Button) host.lookup("#operationApply")).getText());
        assertFalse("OK".equals(((Button) host.lookup("#operationApply")).getText()),
                "the accent verb names the action, never OK");
        assertFalse(ResourceBundle.getBundle("messages", Locale.ENGLISH).containsKey("dialog.ok"),
                "dialog.ok is gone");

        robot.interact(() -> ((Button) host.lookup("#operationCancel")).fire());
        assertFalse(accepted.get(), "Cancel runs nothing");
    }

    @Test
    void pureVersionUpgradeHasNoChangedRowButKeepsTheCommand(FxRobot robot) {
        InstallRequest request = InstallRequest.upgrade("zlib", "1.3.2_0",
                VariantTokens.empty(), List.of("universal"), Messages.english());

        robot.interact(() -> PortOperationDialog.showInstall(modals, i18n, request,
                "/opt/local/bin/port", () -> { }));

        assertEquals("Install zlib", ((Label) host.lookup("#operationDialogTitle")).getText());
        assertNull(host.lookup("#operationVariantBadges"));
        assertNull(host.lookup("#operationFactChanged"));
        assertNotNull(host.lookup("#operationCommand"));
        assertEquals("zlib @1.3.2_0",
                ((Label) host.lookup("#operationFactBuildValue")).getText());
        assertEquals("Install", ((Button) host.lookup("#operationApply")).getText());
    }

    @Test
    void localeSwitchReRendersTitlesFactsAndVerbWhileTheCardIsOpen(FxRobot robot) {
        InstallRequest request = InstallRequest.install("qBittorrent", "5.3.0_1+gui",
                VariantTokens.of(List.of("webui"), List.of("gui")),
                List.of("webui"), Messages.english());

        robot.interact(() -> PortOperationDialog.showInstall(modals, i18n, request,
                "/opt/local/bin/port", () -> { }));

        robot.interact(() -> i18n.setLocale(Locale.GERMAN));

        assertEquals("Varianten auf qBittorrent anwenden",
                ((Label) host.lookup("#operationDialogTitle")).getText());
        assertEquals("Build", ((Label) host.lookup("#operationFactBuild")).getText());
        assertEquals("Geändert", ((Label) host.lookup("#operationFactChanged")).getText());
        assertEquals("Zugriff", ((Label) host.lookup("#operationFactAccess")).getText());
        assertEquals("Befehl", ((Label) host.lookup("#operationCommandLabel")).getText());
        assertEquals("Varianten anwenden",
                ((Button) host.lookup("#operationApply")).getText());
    }

    @Test
    void uninstallLocaleSwitchReRendersCopyAndStopsListeningAfterClose(FxRobot robot) {
        robot.interact(() -> PortOperationDialog.showUninstall(modals, i18n, "ffmpeg",
                "9.0.2_3+gpl2", () -> { }));
        Label title = (Label) host.lookup("#operationDialogTitle");
        assertEquals("Uninstall ffmpeg", title.getText());

        robot.interact(() -> i18n.setLocale(Locale.GERMAN));

        assertEquals("ffmpeg deinstallieren", title.getText());
        assertEquals("Build", ((Label) host.lookup("#operationFactBuild")).getText());
        assertEquals("Zugriff", ((Label) host.lookup("#operationFactAccess")).getText());
        assertEquals("Andere Builds bleiben installiert.",
                ((Label) host.lookup("#operationOtherBuilds")).getText());
        assertEquals("Deinstallieren", ((Button) host.lookup("#operationApply")).getText());

        robot.interact(() -> ((Button) host.lookup("#operationCancel")).fire());
        robot.interact(() -> i18n.setLocale(Locale.FRENCH));
        assertEquals("ffmpeg deinstallieren", title.getText(),
                "the closed card removed its locale listener");
    }
}
