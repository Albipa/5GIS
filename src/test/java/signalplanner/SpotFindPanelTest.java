package signalplanner;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import javax.imageio.ImageIO;
import javax.swing.SwingUtilities;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import kth.gis5g.generator.CityGenerator;
import kth.gis5g.generator.CityParams;
import kth.gis5g.generator.Raster;
import kth.gis5g.view.ColorRamp;
import kth.gis5g.view.RasterView;

class SpotFindPanelTest {
    @TempDir
    Path tempDir;

    @Test
    void spotFindUsesTheSharedInteractiveRasterView() throws Exception {
        CityParams params = new CityParams(4, 2, 1, 1, 0, 1,
                CityParams.SeedStyle.JITTERED_GRID, 0, 0, 0, false,
                CityParams.HeightMode.CONSTANT, 3, 0, 0, 3, 30);
        Raster raster = CityGenerator.generate(params, (completed, total) -> { });
        RasterView[] view = new RasterView[1];

        SwingUtilities.invokeAndWait(() -> {
            SpotFindPanel panel = new SpotFindPanel();
            panel.setCityRaster(raster);
            view[0] = findRasterView(panel);
        });

        assertNotNull(view[0]);
        assertEquals(raster.nRows, view[0].getRaster().nRows);
        assertEquals(raster.nCols, view[0].getRaster().nCols);
    }

    @Test
    void mapDrawsStationRadiusAtRasterScale() {
        MapPanel panel = new MapPanel();
        panel.setSize(new Dimension(124, 124));
        panel.showMap(new BufferedImage(10, 10, BufferedImage.TYPE_INT_ARGB),
                List.of(new Station(4, 4, 3, 10, 2)), 1);
        BufferedImage rendered = new BufferedImage(124, 124, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = rendered.createGraphics();
        panel.paint(graphics);
        graphics.dispose();

        assertTrue(hasStationColorNearRadius(rendered, 57, 57, 20),
                "The radius outline should be two raster cells from the station");
        assertFalse(hasStationColorNearRadius(rendered, 57, 57, 10),
                "The radius outline should not appear at a different radius");
    }

    @Test
    void elevationMapUsesTheCityGeneratorHeightRamp() {
        CityParams params = new CityParams(4, 1, 1, 1, 0, 1,
                CityParams.SeedStyle.JITTERED_GRID, 0, 0, 0, false,
                CityParams.HeightMode.CONSTANT, 3, 0, 0, 3, 30);
        Raster raster = CityGenerator.generate(params, (completed, total) -> { });
        raster.values[0] = new double[]{0, 3, 9, raster.nullValue};
        Layer elevation = new Layer(raster);

        var actual = MapPanel.renderElevation(elevation);
        var expected = ColorRamp.forRaster(raster).render(raster);

        for (int col = 0; col < raster.nCols; col++) {
            assertEquals(expected.getRGB(col, 0), actual.getRGB(col, 0));
        }
    }

    @Test
    void coveredHousesAndRoadsUseDistinctTealGreenColors() {
        CityParams params = new CityParams(2, 1, 1, 1, 0, 1,
                CityParams.SeedStyle.JITTERED_GRID, 0, 0, 0, false,
                CityParams.HeightMode.CONSTANT, 3, 0, 0, 3, 30);
        Layer elevation = new Layer(CityGenerator.generate(params, (completed, total) -> { }));
        elevation.setValue(0, 0, 3);
        elevation.setValue(0, 1, 0);
        Layer coverage = new Layer("coverage", elevation);
        coverage.setValue(0, 0, 1);
        coverage.setValue(0, 1, 1);
        BufferedImage elevationImage = new BufferedImage(2, 1, BufferedImage.TYPE_INT_ARGB);
        elevationImage.setRGB(0, 0, 0xFF808080);
        elevationImage.setRGB(1, 0, 0xFF808080);

        BufferedImage rendered = MapPanel.renderCoverage(elevationImage, elevation, coverage);

        assertEquals(MapPanel.COVERED_HOUSE_COLOR.getRGB(), rendered.getRGB(0, 0));
        assertEquals(MapPanel.COVERED_ROAD_COLOR.getRGB(), rendered.getRGB(1, 0));
        assertFalse(MapPanel.COVERED_HOUSE_COLOR.equals(MapPanel.COVERED_ROAD_COLOR));
    }

    @Test
    void savesCurrentMapAsPngAndAddsExtension() throws Exception {
        CityParams params = new CityParams(10, 10, 1, 1, 0, 1,
                CityParams.SeedStyle.JITTERED_GRID, 0, 0, 0, false,
                CityParams.HeightMode.CONSTANT, 3, 0, 0, 3, 30);
        Raster raster = CityGenerator.generate(params, (completed, total) -> { });
        Path selectedPath = tempDir.resolve("spotfind-map");

        SwingUtilities.invokeAndWait(() -> {
            try {
                SpotFindPanel panel = new SpotFindPanel();
                panel.setCityRaster(raster);
                panel.setSize(new Dimension(800, 600));
                panel.doLayout();
                panel.saveMapImage(selectedPath);
            } catch (Exception exception) {
                throw new RuntimeException(exception);
            }
        });

        Path imagePath = tempDir.resolve("spotfind-map.png");
        assertTrue(Files.isRegularFile(imagePath));
        var image = ImageIO.read(imagePath.toFile());
        assertEquals(800, image.getWidth());
        assertTrue(image.getHeight() > 0);
    }

    private static boolean hasStationColorNearRadius(BufferedImage image, int centerX, int centerY, int radius) {
        for (int y = centerY - 2; y <= centerY + 2; y++) {
            for (int x = centerX + radius - 2; x <= centerX + radius + 2; x++) {
                Color pixel = new Color(image.getRGB(x, y), true);
                if (pixel.getRed() > pixel.getGreen() + 20
                        && pixel.getGreen() > pixel.getBlue() + 10) {
                    return true;
                }
            }
        }
        return false;
    }

    private static RasterView findRasterView(Container container) {
        for (Component component : container.getComponents()) {
            if (component instanceof RasterView rasterView) {
                return rasterView;
            }
            if (component instanceof Container child) {
                RasterView found = findRasterView(child);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }
}
