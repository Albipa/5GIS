package kth.gis5g.view;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;
import java.awt.image.BufferedImage;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;

import kth.gis5g.generator.CityGenerator;
import kth.gis5g.generator.CityParams;
import kth.gis5g.generator.Raster;
import se.kth.ag2411.mapalgebra.Layer;

class RasterViewTest {

    @Test
    void emptyViewCanPaintBeforeAGeneratedCityIsAvailable() {
        RasterView view = new RasterView();
        view.setSize(400, 300);
        BufferedImage canvas = new BufferedImage(400, 300, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = canvas.createGraphics();
        try {
            view.paint(graphics);
        } finally {
            graphics.dispose();
        }

        assertNull(view.getRaster());
        assertNotEquals(0, canvas.getRGB(200, 150));
    }

    @Test
    void paintsRasterAndAcceptsAlignedMarkersAndCoverageOverlays() {
        Raster city = cityRaster();
        RasterView view = new RasterView(city);
        view.setSize(400, 300);
        view.setMarkers(List.of(new RasterView.MarkerPoint(1, 1, "tower", Color.BLUE)));
        view.setRadiusCircles(List.of(new RasterView.RadiusCircle(1, 1, 1, Color.ORANGE)));
        Layer coverage = new Layer("coverage", city.nRows, city.nCols,
                city.origin, city.resolution, -9999);
        coverage.values[1][1] = 1;
        view.setOverlays(List.of(new RasterView.OverlayLayer(coverage, Color.GREEN, 0.5f)));

        BufferedImage canvas = new BufferedImage(400, 300, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = canvas.createGraphics();
        try {
            view.paint(graphics);
        } finally {
            graphics.dispose();
        }

        assertEquals(1, view.getOverlays().size());
        assertNotEquals(0, canvas.getRGB(200, 150));
        assertTrue(hasCircleColorNearRadius(canvas, 167, 117, 66, Color.ORANGE));
    }

    @Test
    void clipsRadiusCirclesToRasterBounds() {
        RasterView view = new RasterView(cityRaster());
        view.setSize(400, 300);
        view.setRadiusCircles(List.of(new RasterView.RadiusCircle(2, 0, 1, Color.MAGENTA)));
        BufferedImage canvas = new BufferedImage(400, 300, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = canvas.createGraphics();
        try {
            view.paint(graphics);
        } finally {
            graphics.dispose();
        }

        assertTrue(hasCircleColorNearRadius(canvas, 101, 183, 66, Color.MAGENTA));
        assertFalse(hasColorOutsideRaster(canvas, 68, 18, 332, 282),
                "The radius outline must not draw outside the raster bounds");
    }

    @Test
    void cursorAnchoredWheelZoomKeepsTheHoveredCellUnderTheCursor() {
        RasterView view = new RasterView(cityRaster());
        view.setSize(400, 300);
        view.fitToView();
        AtomicReference<String> hoveredCell = new AtomicReference<>();
        view.setCellHoverListener((row, col, x, y, value) ->
                hoveredCell.set(row + ":" + col + ":" + x + ":" + y + ":" + value));

        int cursorX = 167;
        int cursorY = 117;
        view.dispatchEvent(new MouseEvent(view, MouseEvent.MOUSE_MOVED,
                System.currentTimeMillis(), 0, cursorX, cursorY, 0, false));
        String beforeZoom = hoveredCell.get();
        assertEquals("1:1:1.5:2.5:6.0", beforeZoom);
        view.dispatchEvent(new MouseWheelEvent(view, MouseEvent.MOUSE_WHEEL,
                System.currentTimeMillis(), 0, cursorX, cursorY, 0, false,
                MouseWheelEvent.WHEEL_UNIT_SCROLL, 1, -1));
        view.dispatchEvent(new MouseEvent(view, MouseEvent.MOUSE_MOVED,
                System.currentTimeMillis(), 0, cursorX, cursorY, 0, false));

        assertEquals(beforeZoom, hoveredCell.get());
    }

    @Test
    void importedLayerOriginIsIncludedInHoverCoordinates() {
        Layer imported = new Layer("imported", 2, 2,
                new double[]{500000, 6500000}, 2.5, -9999);
        RasterView view = new RasterView(Raster.fromLayer(imported));
        view.setSize(400, 300);
        view.fitToView();
        AtomicReference<String> coordinates = new AtomicReference<>();
        view.setCellHoverListener((row, col, x, y, value) ->
                coordinates.set(row + ":" + col + ":" + x + ":" + y));

        moveMouse(view, 168, 118);

        assertEquals("0:0:500001.25:6500003.75", coordinates.get());
    }

    @Test
    void draggingPansAndDoubleClickFitsTheRaster() {
        RasterView view = new RasterView(cityRaster());
        view.setSize(400, 300);
        view.fitToView();
        AtomicReference<String> hoveredCell = new AtomicReference<>();
        view.setCellHoverListener((row, col, x, y, value) ->
                hoveredCell.set(row + ":" + col));
        int centerX = 200;
        int centerY = 150;
        moveMouse(view, centerX, centerY);
        String centerCell = hoveredCell.get();

        view.dispatchEvent(new MouseEvent(view, MouseEvent.MOUSE_PRESSED,
                System.currentTimeMillis(), 0, centerX, centerY, 1, false, MouseEvent.BUTTON1));
        view.dispatchEvent(new MouseEvent(view, MouseEvent.MOUSE_DRAGGED,
                System.currentTimeMillis(), MouseEvent.BUTTON1_DOWN_MASK,
                centerX + 40, centerY + 40, 0, false, MouseEvent.NOBUTTON));
        view.dispatchEvent(new MouseEvent(view, MouseEvent.MOUSE_RELEASED,
                System.currentTimeMillis(), 0, centerX + 40, centerY + 40,
                1, false, MouseEvent.BUTTON1));
        moveMouse(view, centerX, centerY);
        assertNotEquals(centerCell, hoveredCell.get());

        view.dispatchEvent(new MouseEvent(view, MouseEvent.MOUSE_CLICKED,
                System.currentTimeMillis(), 0, centerX, centerY, 2, false, MouseEvent.BUTTON1));
        moveMouse(view, centerX, centerY);
        assertEquals(centerCell, hoveredCell.get());
    }

    @Test
    void leftClickNotifiesTheCellListener() throws InterruptedException {
        RasterView view = new RasterView(cityRaster());
        view.setSize(400, 300);
        view.fitToView();
        CountDownLatch clicked = new CountDownLatch(1);
        AtomicReference<String> cell = new AtomicReference<>();
        view.setCellClickListener((row, col) -> {
            cell.set(row + ":" + col);
            clicked.countDown();
        });

        view.dispatchEvent(new MouseEvent(view, MouseEvent.MOUSE_CLICKED,
                System.currentTimeMillis(), 0, 167, 117, 1, false, MouseEvent.BUTTON1));

        assertTrue(clicked.await(2, TimeUnit.SECONDS));
        assertEquals("1:1", cell.get());
    }

    private void moveMouse(RasterView view, int x, int y) {
        view.dispatchEvent(new MouseEvent(view, MouseEvent.MOUSE_MOVED,
                System.currentTimeMillis(), 0, x, y, 0, false));
    }

    private Raster cityRaster() {
        CityParams params = new CityParams(4, 4, 1, 1, 0, 3,
                CityParams.SeedStyle.JITTERED_GRID, 0, 0, 0, false,
                CityParams.HeightMode.CONSTANT, 6, 0, 0, 3, 12);
        return CityGenerator.generate(params, (done, total) -> { });
    }

    private static boolean hasCircleColorNearRadius(
            BufferedImage image, int centerX, int centerY, int radius, Color target) {
        for (int y = centerY - 2; y <= centerY + 2; y++) {
            for (int x = centerX + radius - 2; x <= centerX + radius + 2; x++) {
                Color pixel = new Color(image.getRGB(x, y), true);
                if (Math.abs(pixel.getRed() - target.getRed()) < 50
                        && Math.abs(pixel.getGreen() - target.getGreen()) < 50
                        && Math.abs(pixel.getBlue() - target.getBlue()) < 50) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean hasColorOutsideRaster(
            BufferedImage image, int left, int top, int right, int bottom) {
        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) {
                if (x >= left && x < right && y >= top && y < bottom) {
                    continue;
                }
                Color pixel = new Color(image.getRGB(x, y), true);
                if (pixel.getRed() > 195 && pixel.getGreen() < 80 && pixel.getBlue() > 195) {
                    return true;
                }
            }
        }
        return false;
    }
}
