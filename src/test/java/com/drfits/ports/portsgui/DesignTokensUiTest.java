package com.drfits.ports.portsgui;

import atlantafx.base.theme.PrimerDark;
import atlantafx.base.theme.PrimerLight;
import javafx.application.Application;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.SnapshotParameters;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TableView;
import javafx.scene.image.PixelReader;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.paint.Paint;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.testfx.api.FxRobot;
import org.testfx.framework.junit5.ApplicationExtension;
import org.testfx.framework.junit5.Start;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicReference;
import java.util.zip.CRC32;
import java.util.zip.Deflater;

import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Design-token layer (#51): looked-up colours must resolve in Primer Dark and Primer Light, and
 * a headless snapshot of each theme must be non-empty and visibly different. No image equality.
 */
@ExtendWith(ApplicationExtension.class)
class DesignTokensUiTest {

    private Stage stage;

    @Start
    void start(Stage stage) {
        this.stage = stage;
    }

    @AfterEach
    void restoreLightTheme() {
        Application.setUserAgentStylesheet(new PrimerLight().getUserAgentStylesheet());
    }

    @Test
    void tokensResolveInBothThemes(FxRobot robot) {
        Paint[] light = resolve(robot, false);
        Paint[] dark = resolve(robot, true);
        for (int i = 0; i < light.length; i++) {
            assertNotNull(light[i], "light token " + i + " must resolve");
            assertNotNull(dark[i], "dark token " + i + " must resolve");
            assertNotEquals(light[i], dark[i], "token " + i + " must flip with the theme");
        }
    }

    @Test
    void screenshotsAreNonEmptyAndThemeSpecific(FxRobot robot) throws IOException {
        Path dir = Path.of("target", "screens");
        Files.createDirectories(dir);
        Path lightFile = dir.resolve("design-tokens-light.png");
        Path darkFile = dir.resolve("design-tokens-dark.png");
        double light = snapshot(robot, false, lightFile);
        double dark = snapshot(robot, true, darkFile);

        assertTrue(Files.size(lightFile) > 0, "light snapshot written");
        assertTrue(Files.size(darkFile) > 0, "dark snapshot written");
        assertTrue(light - dark > 0.4,
                "dark must be clearly darker (light=" + light + ", dark=" + dark + ")");
    }

    private Paint[] resolve(FxRobot robot, boolean dark) {
        AtomicReference<Paint[]> result = new AtomicReference<>();
        robot.interact(() -> {
            Fixture fixture = mount(dark);
            result.set(new Paint[]{
                    background(fixture.card),
                    fixture.title.getTextFill(),
                    background(fixture.elevated),
                    border(fixture.border),
                    background(fixture.faint),
                    background(fixture.scroll)
            });
        });
        return result.get();
    }

    private double snapshot(FxRobot robot, boolean dark, Path file) {
        AtomicReference<Double> luminance = new AtomicReference<>();
        robot.interact(() -> {
            Fixture fixture = mount(dark);
            WritableImage image = fixture.root.snapshot(new SnapshotParameters(), null);
            int width = (int) image.getWidth();
            int height = (int) image.getHeight();
            assertTrue(width > 0 && height > 0, "snapshot has pixels");
            PixelReader reader = image.getPixelReader();
            double sum = 0;
            for (int y = 0; y < height; y++) {
                for (int x = 0; x < width; x++) {
                    Color color = reader.getColor(x, y);
                    sum += 0.2126 * color.getRed() + 0.7152 * color.getGreen()
                            + 0.0722 * color.getBlue();
                }
            }
            try {
                writePng(image, file);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
            luminance.set(sum / (width * (double) height));
        });
        return luminance.get();
    }

    private Fixture mount(boolean dark) {
        Application.setUserAgentStylesheet(dark
                ? new PrimerDark().getUserAgentStylesheet()
                : new PrimerLight().getUserAgentStylesheet());
        Fixture fixture = buildFixture();
        Scene scene = new Scene(fixture.root, 480, 320);
        scene.getStylesheets().add(UiTestSupport.stylesheet());
        stage.setScene(scene);
        stage.show();
        fixture.root.applyCss();
        fixture.root.layout();
        return fixture;
    }

    private static Fixture buildFixture() {
        Label title = new Label("Token probe");
        title.getStyleClass().add("app-title");

        VBox card = new VBox(title, new Label("Card body"));
        card.getStyleClass().add("settings-group");

        Region elevated = probe("-fx-background-color: -color-bg-elevated;");
        Region border = probe("-fx-border-color: -color-border-strong; -fx-border-width: 1;");
        Region faint = probe("-fx-background-color: -color-fg-faint;");
        Region scroll = probe("-fx-background-color: -color-scroll-thumb;");

        BorderPane root = new BorderPane(new VBox(8,
                card, elevated, border, faint, scroll, new TableView<String>(), new Button("Action")));
        root.getStyleClass().add("app-root");
        return new Fixture(root, card, title, elevated, border, faint, scroll);
    }

    private static Region probe(String style) {
        Region region = new Region();
        region.setMinHeight(8);
        region.setStyle(style);
        return region;
    }

    private static Paint background(Region region) {
        return region.getBackground().getFills().get(0).getFill();
    }

    private static Paint border(Region region) {
        return region.getBorder().getStrokes().get(0).getTopStroke();
    }

    /** Minimal PNG writer: AWT is banned in tests (see AwtIsolationTest). */
    private static void writePng(WritableImage image, Path file) throws IOException {
        int width = (int) image.getWidth();
        int height = (int) image.getHeight();
        PixelReader reader = image.getPixelReader();
        byte[] raw = new byte[(width * 4 + 1) * height];
        int offset = 0;
        for (int y = 0; y < height; y++) {
            raw[offset++] = 0;
            for (int x = 0; x < width; x++) {
                Color color = reader.getColor(x, y);
                raw[offset++] = (byte) channel(color.getRed());
                raw[offset++] = (byte) channel(color.getGreen());
                raw[offset++] = (byte) channel(color.getBlue());
                raw[offset++] = (byte) channel(color.getOpacity());
            }
        }
        try (OutputStream out = Files.newOutputStream(file)) {
            out.write(new byte[]{(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1a, '\n'});
            ByteArrayOutputStream header = new ByteArrayOutputStream();
            try (DataOutputStream data = new DataOutputStream(header)) {
                data.writeInt(width);
                data.writeInt(height);
                data.writeByte(8);
                data.writeByte(6);
                data.writeByte(0);
                data.writeByte(0);
                data.writeByte(0);
            }
            writeChunk(out, "IHDR", header.toByteArray());
            writeChunk(out, "IDAT", deflate(raw));
            writeChunk(out, "IEND", new byte[0]);
        }
    }

    private static int channel(double value) {
        return Math.max(0, Math.min(255, (int) Math.round(value * 255)));
    }

    private static byte[] deflate(byte[] data) {
        Deflater deflater = new Deflater();
        deflater.setInput(data);
        deflater.finish();
        ByteArrayOutputStream out = new ByteArrayOutputStream(data.length / 4);
        byte[] buffer = new byte[8192];
        while (!deflater.finished()) {
            int count = deflater.deflate(buffer);
            out.write(buffer, 0, count);
        }
        deflater.end();
        return out.toByteArray();
    }

    private static void writeChunk(OutputStream out, String type, byte[] data) throws IOException {
        byte[] name = type.getBytes(StandardCharsets.US_ASCII);
        out.write(ByteBuffer.allocate(4).putInt(data.length).array());
        out.write(name);
        out.write(data);
        CRC32 crc = new CRC32();
        crc.update(name);
        crc.update(data);
        out.write(ByteBuffer.allocate(4).putInt((int) crc.getValue()).array());
    }

    private record Fixture(Parent root, Region card, Label title, Region elevated, Region border,
                           Region faint, Region scroll) {
    }
}
