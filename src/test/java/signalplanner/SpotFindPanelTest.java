package signalplanner;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Dimension;
import java.nio.file.Files;
import java.nio.file.Path;

import javax.imageio.ImageIO;
import javax.swing.SwingUtilities;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import kth.gis5g.generator.CityGenerator;
import kth.gis5g.generator.CityParams;
import kth.gis5g.generator.Raster;
import kth.gis5g.view.ColorRamp;

class SpotFindPanelTest {
    @TempDir
    Path tempDir;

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
}
