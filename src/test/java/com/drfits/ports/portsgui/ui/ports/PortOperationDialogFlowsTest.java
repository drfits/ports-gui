package com.drfits.ports.portsgui.ui.ports;

import atlantafx.base.theme.PrimerLight;
import com.drfits.ports.portsgui.core.InstallRequest;
import com.drfits.ports.portsgui.core.Messages;
import com.drfits.ports.portsgui.core.VariantTokens;
import com.drfits.ports.portsgui.ui.AppStylesheet;
import com.drfits.ports.portsgui.ui.I18n;
import com.drfits.ports.portsgui.ui.components.ModalHost;
import com.drfits.ports.portsgui.ui.components.ModalRelay;
import javafx.application.Application;
import javafx.geometry.Orientation;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollBar;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.testfx.api.FxRobot;
import org.testfx.framework.junit5.ApplicationExtension;
import org.testfx.framework.junit5.Start;
import org.testfx.util.WaitForAsyncUtils;

import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * #119 acceptance: one 480 px shell for install, variants and uninstall, with the verb as the
 * primary label, no {@code OK}, the command present only when one will run, and no body scroll at
 * the 560 px window height.
 */
@ExtendWith(ApplicationExtension.class)
class PortOperationDialogFlowsTest {

    private static final double WINDOW_HEIGHT = 560;
    private static final double CARD_WIDTH = 480;

    private final I18n i18n = new I18n(Locale.ENGLISH);
    private final ModalRelay modals = new ModalRelay();
    private ModalHost host;
    private Stage stage;

    @Start
    void start(Stage stage) {
        this.stage = stage;
        Application.setUserAgentStylesheet(new PrimerLight().getUserAgentStylesheet());
        host = new ModalHost();
        Scene scene = new Scene(new StackPane(new Label("host"), host), 700, WINDOW_HEIGHT);
        AppStylesheet.install(scene);
        stage.setScene(scene);
        stage.show();
        modals.attach(host);
    }

    @Test
    void installVariantsAndUninstallShareTheShellWithTheRightVerbAndBody(FxRobot robot)
            throws Exception {
        InstallRequest upgrade = InstallRequest.upgrade("zlib", "1.3.2_0",
                VariantTokens.empty(), List.of("universal"), Messages.english());
        robot.interact(() -> PortOperationDialog.showInstall(modals, i18n, upgrade,
                "/opt/local/bin/port", () -> { }));
        awaitCard();

        assertEquals("Install zlib", label("#operationDialogTitle"));
        assertEquals("zlib @1.3.2_0", label("#operationFactBuildValue"));
        assertEquals("Install", buttonText("#operationApply"));
        assertEquals("sudo /opt/local/bin/port upgrade zlib", label("#operationCommand"));
        assertNull(host.lookup("#operationOtherBuilds"));
        assertNoBodyScroll();
        assertEquals(CARD_WIDTH, host.lookup("#operationDialogCard").getLayoutBounds().getWidth(),
                0.5, "the confirmation card is 480 px");

        cancel(robot);

        InstallRequest variants = InstallRequest.install("ffmpeg", "9.0.2_3",
                VariantTokens.of(List.of("gpl3"), List.of("x11")),
                List.of("gpl3"), Messages.english());
        robot.interact(() -> PortOperationDialog.showInstall(modals, i18n, variants,
                "/opt/local/bin/port", () -> { }));
        awaitCard();

        assertEquals("Apply Variants to ffmpeg", label("#operationDialogTitle"));
        assertEquals("ffmpeg @9.0.2_3", label("#operationFactBuildValue"));
        assertEquals("Changed", label("#operationFactChanged"));
        assertEquals("Apply Variants", buttonText("#operationApply"));
        assertEquals("sudo /opt/local/bin/port install ffmpeg +gpl3 -x11",
                label("#operationCommand"));
        assertNoBodyScroll();

        cancel(robot);

        robot.interact(() -> PortOperationDialog.showUninstall(modals, i18n, "ffmpeg",
                "9.0.2_3+gpl2+nonfree", () -> { }));
        awaitCard();

        assertEquals("Uninstall ffmpeg", label("#operationDialogTitle"));
        assertEquals("ffmpeg @9.0.2_3", label("#operationFactBuildValue"));
        assertEquals("Other builds stay installed.", label("#operationOtherBuilds"));
        assertEquals("Uninstall", buttonText("#operationApply"));
        assertNull(host.lookup("#operationCommand"), "uninstall shows no command card");
        assertNull(host.lookup("#operationVariantBadges"));
        Button cancel = (Button) host.lookup("#operationCancel");
        Button confirm = (Button) host.lookup("#operationApply");
        assertFalse(cancel.isDefaultButton(), "Cancel is neutral, not the default");
        assertTrue(confirm.isDefaultButton(), "the verb is the accent default");
        assertTrue(confirm.getStyleClass().contains("accent"));
        assertFalse(confirm.getStyleClass().contains("danger"),
                "a deliberately chosen destructive verb stays accent, not red");
        assertNoBodyScroll();
    }

    /**
     * 119-002: a wrapping command must raise the card's preferred height, not open a body scrollbar.
     * The exact 3-chip reproduction runs in en and ru; a longer 5-chip command proves the wrap and
     * the constrained 392 px line width. The ru Access sentence adds another 14 px.
     */
    @Test
    void wrappedCommandKeepsTheFullLineAndNoBodyScrollInEnglishAndRussian(FxRobot robot)
            throws Exception {
        robot.interact(() -> {
            stage.setWidth(900);
            stage.setHeight(WINDOW_HEIGHT);
        });

        String command = "sudo /opt/local/bin/port install ffmpeg +gpl3 +x264 -x11";
        openVariants(robot, Messages.english(), List.of("gpl3", "x264"));
        assertEquals("Apply Variants to ffmpeg", label("#operationDialogTitle"));
        assertEquals(command, label("#operationCommand"));
        assertNoNestedCommandBox();
        assertNoBodyScroll();
        cancel(robot);

        robot.interact(() -> i18n.setLocale(Locale.forLanguageTag("ru")));
        openVariants(robot, i18n.messages(), List.of("gpl3", "x264"));
        assertEquals("Применить варианты к ffmpeg", label("#operationDialogTitle"));
        assertEquals(command, label("#operationCommand"));
        assertNoBodyScroll();
        cancel(robot);

        String wrapping = "sudo /opt/local/bin/port install ffmpeg "
                + "+gpl3 +x264 +universal +nonfree +vmaf -x11";
        robot.interact(() -> i18n.setLocale(Locale.ENGLISH));
        openVariants(robot, Messages.english(),
                List.of("gpl3", "x264", "universal", "nonfree", "vmaf"));
        assertEquals(wrapping, label("#operationCommand"));
        Label wrappingLabel = (Label) host.lookup("#operationCommand");
        assertEquals(392, wrappingLabel.getWidth(), 0.5,
                "the line is constrained to the card content width");
        assertTrue(wrappingLabel.getLayoutBounds().getHeight() > 20,
                "the wrapping line raises the card's preferred height");
        assertNoBodyScroll();
        cancel(robot);

        robot.interact(() -> i18n.setLocale(Locale.forLanguageTag("ru")));
        openVariants(robot, i18n.messages(),
                List.of("gpl3", "x264", "universal", "nonfree", "vmaf"));
        assertEquals(wrapping, label("#operationCommand"));
        assertNoBodyScroll();
        cancel(robot);
    }

    private void openVariants(FxRobot robot, Messages messages, List<String> added)
            throws Exception {
        InstallRequest request = InstallRequest.install("ffmpeg", "9.0.2_3+gpl2+nonfree",
                VariantTokens.of(added, List.of("x11")), added, messages);
        robot.interact(() -> PortOperationDialog.showInstall(modals, i18n, request,
                "/opt/local/bin/port", () -> { }));
        awaitCard();
    }

    private void assertNoNestedCommandBox() {
        Label command = (Label) host.lookup("#operationCommand");
        assertNull(command.getBackground(), "no nested box inside the command card");
        assertNull(command.getBorder(), "no nested box inside the command card");
    }

    private void awaitCard() throws Exception {
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> host.lookup("#operationFactBuildValue") != null
                        && host.lookup("#operationDialogCard").getLayoutBounds().getWidth() > 0);
        WaitForAsyncUtils.waitForFxEvents();
    }

    private void assertNoBodyScroll() {
        ScrollPane body = (ScrollPane) host.lookup("#operationDialogBody");
        boolean verticalVisible = body.lookupAll(".scroll-bar").stream()
                .anyMatch(node -> node instanceof ScrollBar bar
                        && bar.getOrientation() == Orientation.VERTICAL && bar.isVisible());
        assertFalse(verticalVisible, "the card body fits without a vertical scrollbar");
    }

    private void cancel(FxRobot robot) throws Exception {
        robot.interact(((Button) host.lookup("#operationCancel"))::fire);
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> host.active() == null);
    }

    private String label(String selector) {
        return ((Label) host.lookup(selector)).getText();
    }

    private String buttonText(String selector) {
        return ((Button) host.lookup(selector)).getText();
    }
}
