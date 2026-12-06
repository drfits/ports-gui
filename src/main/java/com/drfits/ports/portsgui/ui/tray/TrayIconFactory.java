package com.drfits.ports.portsgui.ui.tray;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;

/**
 * Draws the menu-bar glyph in code: a stroke-only isometric cube on a fully transparent
 * background. macOS treats it as a template image and tints it for light and dark menu bars.
 * Geometry is defined in a 36-unit design box and scaled linearly to the requested pixel size,
 * so 36 px is 2× the 18 px mark. No file IO, no cached bitmaps.
 */
public final class TrayIconFactory {

    /** Base design box; every path coordinate below is expressed in these units. */
    private static final float BASE = 36f;
    private static final Color INK = Color.BLACK;

    private TrayIconFactory() {
    }

    public static BufferedImage monochrome(int size) {
        int pixels = Math.max(8, size);
        BufferedImage image = new BufferedImage(pixels, pixels, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = image.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                    RenderingHints.VALUE_ANTIALIAS_ON);
            g.setColor(INK);
            // Draw in design units: scaling the graphics scales the pen width with it.
            float scale = pixels / BASE;
            g.scale(scale, scale);
            g.setStroke(stroke(2.4f));
            g.draw(outline());
            g.setStroke(stroke(2.2f));
            g.draw(topEdges());
            g.draw(centreEdge());
            g.setStroke(stroke(2f));
            g.draw(ridge());
        } finally {
            g.dispose();
        }
        return image;
    }

    private static BasicStroke stroke(float width) {
        return new BasicStroke(width, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND);
    }

    /** The cube silhouette: hexagon with vertical left and right edges. */
    private static Path2D.Float outline() {
        Path2D.Float path = new Path2D.Float();
        path.moveTo(18f, 4.5f);
        path.lineTo(30.5f, 11.5f);
        path.lineTo(30.5f, 24.5f);
        path.lineTo(18f, 31.5f);
        path.lineTo(5.5f, 24.5f);
        path.lineTo(5.5f, 11.5f);
        path.closePath();
        return path;
    }

    /** The two top edges meeting at the centre of the upper face. */
    private static Path2D.Float topEdges() {
        Path2D.Float path = new Path2D.Float();
        path.moveTo(5.5f, 11.5f);
        path.lineTo(18f, 18.5f);
        path.lineTo(30.5f, 11.5f);
        return path;
    }

    /** The vertical centre edge from the upper face down to the bottom vertex. */
    private static Path2D.Float centreEdge() {
        Path2D.Float path = new Path2D.Float();
        path.moveTo(18f, 18.5f);
        path.lineTo(18f, 31.5f);
        return path;
    }

    /** The shorter ridge on the upper-left face. */
    private static Path2D.Float ridge() {
        Path2D.Float path = new Path2D.Float();
        path.moveTo(11.8f, 8f);
        path.lineTo(24.2f, 15f);
        return path;
    }
}
