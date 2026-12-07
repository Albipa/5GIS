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
import java.io.BufferedWriter;
import java.io.StringWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.BitSet;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.Predicate;

import javax.imageio.ImageIO;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JToggleButton;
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
            view[0] = findComponent(panel, RasterView.class, rasterView -> true);
        });

        assertNotNull(view[0]);
        assertEquals(raster.nRows, view[0].getRaster().nRows);
        assertEquals(raster.nCols, view[0].getRaster().nCols);
    }

    @Test
    void runCalculatesCoverageForStationsImportedIntoTheActiveRaster() throws Exception {
        var source = new se.kth.ag2411.mapalgebra.Layer(
                "elevation", 1, 4, new double[]{0, 0}, 1, -9999);
        Path csv = Files.writeString(tempDir.resolve("stations.csv"), "row,col\n0,1\n");
        CountDownLatch resultReady = new CountDownLatch(1);
        SpotFindPanel[] panels = new SpotFindPanel[1];

        SwingUtilities.invokeAndWait(() -> {
            SpotFindPanel panel = new SpotFindPanel();
            panels[0] = panel;
            panel.setCityRaster(Raster.fromLayer(source));
            try {
                panel.importStations(csv);
            } catch (java.io.IOException ex) {
                throw new AssertionError(ex);
            }
            JToggleButton coverage = findComponent(panel, JToggleButton.class,
                    button -> "Coverage".equals(button.getText()));
            coverage.addPropertyChangeListener("enabled", event -> {
                if (Boolean.TRUE.equals(event.getNewValue())) {
                    resultReady.countDown();
                }
            });
            findComponent(panel, JButton.class, button -> "Run".equals(button.getText())).doClick();
        });

        assertTrue(resultReady.await(10, TimeUnit.SECONDS));
        SwingUtilities.invokeAndWait(() -> {
            SpotFindPanel panel = panels[0];
            assertNotNull(findComponent(panel, JLabel.class,
                    label -> "Coverage 100.0%   |   Stations 1 (1 imported, 0 new)".equals(label.getText())));
            panel.setCityRaster(Raster.fromLayer(source));
            JButton clear = findComponent(panel, JButton.class,
                    button -> "Clear imported stations".equals(button.getText()));
            assertFalse(clear.isEnabled());
        });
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
    void largeElevationPreviewIsDownscaledToDisplayDimensions() {
        se.kth.ag2411.mapalgebra.Layer source = new se.kth.ag2411.mapalgebra.Layer(
                "elevation", 1500, 2000, new double[]{0, 0}, 1, -9999);
        Layer elevation = new Layer(Raster.fromLayer(source));

        BufferedImage preview = MapPanel.renderElevation(elevation);

        assertEquals(MapPanel.MAX_PREVIEW_WIDTH, preview.getWidth());
        assertEquals(MapPanel.MAX_PREVIEW_HEIGHT, preview.getHeight());
    }

    @Test
    void coverageGridIsWrittenIncrementallyWithExpectedAsciiGridValues() throws Exception {
        se.kth.ag2411.mapalgebra.Layer source = new se.kth.ag2411.mapalgebra.Layer(
                "elevation", 2, 2, new double[]{0, 0}, 1, -9999);
        source.values[0][0] = -9999;
        Layer elevation = new Layer(Raster.fromLayer(source));
        BitSet coverage = new BitSet(4);
        coverage.set(1);
        coverage.set(2);
        StringWriter output = new StringWriter();
        BufferedWriter writer = new BufferedWriter(output);

        SpotFindPanel.writeCoverageGrid(writer, elevation, coverage);
        writer.flush();

        String newline = System.lineSeparator();
        assertEquals(String.join(newline, "ncols 2", "nrows 2", "xllcorner 0.0", "yllcorner 0.0",
                "cellsize 1.0", "NODATA_value -9999.0", "-9999.0 1", "1 0", ""), output.toString());
    }

    @Test
    void coveredHousesAndRoadsUseDistinctTealGreenColors() {
        CityParams params = new CityParams(2, 1, 1, 1, 0, 1,
                CityParams.SeedStyle.JITTERED_GRID, 0, 0, 0, false,
                CityParams.HeightMode.CONSTANT, 3, 0, 0, 3, 30);
        Layer elevation = new Layer(CityGenerator.generate(params, (completed, total) -> { }));
        elevation.setValue(0, 0, 3);
        elevation.setValue(0, 1, 0);
        BitSet coverage = new BitSet(2);
        coverage.set(0, 2);

        BufferedImage rendered = MapPanel.renderCoverage(elevation, coverage, 2, 1);

        assertEquals(colorWithShade(MapPanel.COVERED_HOUSE_COLOR, 8), rendered.getRGB(0, 0));
        assertEquals(colorWithShade(MapPanel.COVERED_ROAD_COLOR, 4), rendered.getRGB(1, 0));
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

    private static int colorWithShade(Color color, int shade) {
        return 0xFF000000
                | (color.getRed() + shade) << 16
                | (color.getGreen() + shade) << 8
                | (color.getBlue() + shade);
    }

    private static <T extends Component> T findComponent(Container container, Class<T> type, Predicate<T> matches) {
        for (Component component : container.getComponents()) {
            if (type.isInstance(component) && matches.test(type.cast(component))) {
                return type.cast(component);
            }
            if (component instanceof Container child) {
                T found = findComponent(child, type, matches);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }
}
