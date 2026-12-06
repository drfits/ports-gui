package com.drfits.ports.portsgui.ui.tray;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.function.IntBinaryOperator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Raster contract of the menu-bar glyph: a stroke-only isometric cube with transparent
 * background, black ink only (template-image safe), centred and proportional.
 */
class TrayIconFactoryTest {

    @ParameterizedTest
    @ValueSource(ints = {8, 16, 18, 36, 48})
    void cornersAreFullyTransparent(int size) {
        var image = TrayIconFactory.monochrome(size);

        assertEquals(size, image.getWidth());
        assertEquals(size, image.getHeight());
        assertTrue(image.getColorModel().hasAlpha(), "the glyph needs an alpha channel");
        assertEquals(0, alpha(image.getRGB(0, 0)));
        assertEquals(0, alpha(image.getRGB(size - 1, 0)));
        assertEquals(0, alpha(image.getRGB(0, size - 1)));
        assertEquals(0, alpha(image.getRGB(size - 1, size - 1)));
    }

    @ParameterizedTest
    @ValueSource(ints = {8, 16, 18, 36, 48})
    void everyVisiblePixelIsPureBlack(int size) {
        var image = TrayIconFactory.monochrome(size);
        int visible = 0;

        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                int rgba = image.getRGB(x, y);
                if (alpha(rgba) == 0) {
                    continue;
                }
                visible++;
                assertEquals(0, rgba & 0x00FF_FFFF, "ink must stay black at " + x + "," + y);
            }
        }
        assertTrue(visible > 0, "the glyph must draw ink");
    }

    @ParameterizedTest
    @ValueSource(ints = {16, 18, 36, 48})
    void designSizesContainOpaqueInk(int size) {
        var image = TrayIconFactory.monochrome(size);
        int opaque = 0;

        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                if (alpha(image.getRGB(x, y)) == 255) {
                    opaque++;
                }
            }
        }
        assertTrue(opaque > 0, "stroke interiors must be fully opaque at " + size + " px");
    }

    @ParameterizedTest
    @ValueSource(ints = {18, 36, 48})
    void strokeIsInkedOnTheUpperRidgeAndTheLowerFace(int size) {
        assertTrue(hasInk(size, 15.0, 9.0, 21.0, 14.0),
                "top ridge (design 11.8,8 -> 24.2,15) must be stroked at " + size + " px");
        // The bottom vertex is shared by the centre edge and both lower hexagon edges, so no
        // band can isolate it; the lower-left edge midpoint proves the lower face is stroked.
        assertTrue(hasInk(size, 10.5, 27.0, 13.5, 29.0),
                "lower-left hexagon edge (design 5.5,24.5 -> 18,31.5) must be stroked at "
                        + size + " px");
    }

    /**
     * Passband thickness per path at 36 px, where one design unit is one pixel. Each probe sums
     * alpha coverage across one row/column, so antialiased edge pixels count fractionally and a
     * width regression (not rasterisation noise) fails the assertion.
     */
    @Test
    void strokeWidthsStayPinnedAtThirtySixPixels() {
        var image = TrayIconFactory.monochrome(36);

        // Outer hexagon, 2.4 units: right vertical edge (design x=30.5) on a clean row.
        assertEquals(2.4, rowCoverage(image::getRGB, 18, 28, 34), 0.3,
                "outer hexagon stroke must stay 2.4 design units");

        // Vertical centre edge, 2.2 units: a row below the upper face only meets this stroke.
        assertEquals(2.2, rowCoverage(image::getRGB, 25, 15, 21), 0.3,
                "centre edge stroke must stay 2.2 design units");

        // Top V, 2.2 units: left arm (design 5.5,11.5 -> 18,18.5) cut by a column.
        assertEquals(2.2,
                columnCoverage(image::getRGB, 10, 12, 17) * horizontalShare(5.5, 11.5, 18, 18.5),
                0.3, "top V stroke must stay 2.2 design units");

        // Ridge, 2.0 units: design 11.8,8 -> 24.2,15, sampled between the neighbouring strokes.
        assertEquals(2.0,
                columnCoverage(image::getRGB, 15, 9, 13) * horizontalShare(11.8, 8, 24.2, 15),
                0.3, "ridge stroke must stay 2.0 design units");
    }

    @ParameterizedTest
    @ValueSource(ints = {16, 18, 36, 48})
    void designExtentsStayInsideTheBitmap(int size) {
        int[] box = inkBox(size, 0);

        assertTrue(box[0] >= 1, "left inset lost at " + size + " px");
        assertTrue(box[1] >= 1, "top inset lost at " + size + " px");
        assertTrue(box[2] <= size - 2, "right inset lost at " + size + " px");
        assertTrue(box[3] <= size - 2, "bottom inset lost at " + size + " px");
        assertEquals(0, ringInk(size), "outermost pixel ring must stay clear at " + size + " px");
    }

    @Test
    void tinyRequestOnlyBleedsAtTheBottomVertex() {
        var image = TrayIconFactory.monochrome(8);
        int[] box = inkBox(8, 0);

        assertTrue(box[0] >= 1);
        assertTrue(box[1] >= 1);
        assertTrue(box[2] <= 6);
        // Accepted deviation at the 8 px floor: the 2.4-unit outline stroke is only ~0.53 px
        // wide, so the bottom vertex cannot hold the 1 px inset used at 16 px and above. It
        // bleeds ~0.87 px and reaches the last row; the mark is never shown this small.
        assertEquals(7, box[3], "the 8 px mark is documented to bleed to the last row");
        for (int y = 0; y < 8; y++) {
            for (int x = 0; x < 8; x++) {
                if (isRing(x, y, 8) && alpha(image.getRGB(x, y)) > 0) {
                    assertEquals(7, y, "only the bottom edge may touch the border below 16 px");
                    assertTrue(x >= 2 && x <= 5, "bleed must stay at the bottom vertex, was " + x);
                }
            }
        }
        assertFalse(alpha(image.getRGB(0, 7)) > 0, "bottom-left corner stays transparent");
        assertFalse(alpha(image.getRGB(7, 7)) > 0, "bottom-right corner stays transparent");
    }

    @Test
    void thirtySixIsTwiceTheEighteenPixelMark() {
        int[] small = inkBox(18, 128);
        int[] large = inkBox(36, 128);

        int smallWidth = small[2] - small[0] + 1;
        int smallHeight = small[3] - small[1] + 1;
        int largeWidth = large[2] - large[0] + 1;
        int largeHeight = large[3] - large[1] + 1;
        assertTrue(Math.abs(largeWidth - 2 * smallWidth) <= 2,
                "width must double within two pixels: " + smallWidth + " -> " + largeWidth);
        assertTrue(Math.abs(largeHeight - 2 * smallHeight) <= 2,
                "height must double within two pixels: " + smallHeight + " -> " + largeHeight);

        double smallInk = solidInkFraction(18);
        double largeInk = solidInkFraction(36);
        assertTrue(Math.abs(largeInk - smallInk) <= 0.05,
                "solid ink ratio must be scale invariant: " + smallInk + " vs " + largeInk);
    }

    @Test
    void tinyRequestsStillProduceARenderableGlyph() {
        var image = TrayIconFactory.monochrome(0);

        assertTrue(image.getWidth() >= 8);
        assertTrue(inkBox(0, 0)[2] > 0);
    }

    /** Any visible ink inside the design rectangle {@code [x0,y0]-[x1,y1]} at {@code size}. */
    private static boolean hasInk(int size, double x0, double y0, double x1, double y1) {
        var image = TrayIconFactory.monochrome(size);
        double unit = size / 36.0;
        int fromX = Math.max(0, (int) Math.floor(x0 * unit));
        int fromY = Math.max(0, (int) Math.floor(y0 * unit));
        int toX = Math.min(size - 1, (int) Math.ceil(x1 * unit));
        int toY = Math.min(size - 1, (int) Math.ceil(y1 * unit));
        for (int y = fromY; y <= toY; y++) {
            for (int x = fromX; x <= toX; x++) {
                if (alpha(image.getRGB(x, y)) > 0) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * Alpha coverage of one row in pixels: the horizontal chord through the stroke. Antialiased
     * edge pixels contribute fractionally, so the sum is the true geometric width, not a count.
     */
    private static double rowCoverage(IntBinaryOperator rgb, int y, int xFrom, int xTo) {
        double coverage = 0;
        for (int x = xFrom; x <= xTo; x++) {
            coverage += alpha(rgb.applyAsInt(x, y)) / 255.0;
        }
        return coverage;
    }

    /** Alpha coverage of one column in pixels: the vertical chord through the stroke. */
    private static double columnCoverage(IntBinaryOperator rgb, int x, int yFrom, int yTo) {
        double coverage = 0;
        for (int y = yFrom; y <= yTo; y++) {
            coverage += alpha(rgb.applyAsInt(x, y)) / 255.0;
        }
        return coverage;
    }

    /** {@code |dx| / length} of a design segment: converts a column chord back to pen width. */
    private static double horizontalShare(double x0, double y0, double x1, double y1) {
        double dx = x1 - x0;
        double dy = y1 - y0;
        return Math.abs(dx) / Math.hypot(dx, dy);
    }

    /** Visible bounds {@code [minX, minY, maxX, maxY]}, inclusive, of ink at {@code size}. */
    private static int[] inkBox(int size, int minAlpha) {
        var image = TrayIconFactory.monochrome(size);
        int width = image.getWidth();
        int height = image.getHeight();
        int minX = width;
        int minY = height;
        int maxX = -1;
        int maxY = -1;
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                if (alpha(image.getRGB(x, y)) > minAlpha) {
                    minX = Math.min(minX, x);
                    minY = Math.min(minY, y);
                    maxX = Math.max(maxX, x);
                    maxY = Math.max(maxY, y);
                }
            }
        }
        return new int[]{minX, minY, maxX, maxY};
    }

    /** Share of pixels whose coverage is at least half opaque – stable under resampling. */
    private static double solidInkFraction(int size) {
        var image = TrayIconFactory.monochrome(size);
        int solid = 0;
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                if (alpha(image.getRGB(x, y)) >= 128) {
                    solid++;
                }
            }
        }
        return solid / (double) (size * size);
    }

    private static int ringInk(int size) {
        var image = TrayIconFactory.monochrome(size);
        int ink = 0;
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                if (isRing(x, y, size) && alpha(image.getRGB(x, y)) > 0) {
                    ink++;
                }
            }
        }
        return ink;
    }

    private static boolean isRing(int x, int y, int size) {
        return x == 0 || y == 0 || x == size - 1 || y == size - 1;
    }

    private static int alpha(int rgba) {
        return rgba >>> 24;
    }
}
