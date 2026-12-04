package kth.gis5g.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Component;
import java.awt.Container;
import java.util.concurrent.atomic.AtomicReference;

import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.SwingUtilities;
import javax.swing.JTextField;

import org.junit.jupiter.api.Test;

import kth.gis5g.generator.Raster;
import kth.gis5g.generator.CityParams;
import kth.gis5g.project.Project;
import kth.gis5g.view.RasterView;

class GeneratorPanelTest {

    @Test
    void generateButtonAddsCityToProjectAndFitsTheBoundView() throws Exception {
        Project project = new Project();
        AtomicReference<RasterView> viewReference = new AtomicReference<>();

        SwingUtilities.invokeAndWait(() -> {
            RasterView rasterView = new RasterView();
            GeneratorPanel panel = new GeneratorPanel();
            panel.bind(project, rasterView);
            JButton generateButton = findButton(panel, "Generate");
            assertNotNull(generateButton);
            generateButton.doClick();
            viewReference.set(rasterView);
        });

        long deadline = System.nanoTime() + 10_000_000_000L;
        Raster displayed = null;
        while (System.nanoTime() < deadline) {
            SwingUtilities.invokeAndWait(() -> { });
            displayed = viewReference.get().getRaster();
            if (displayed != null) {
                break;
            }
            Thread.sleep(10);
        }

        assertNotNull(displayed, "Background generation should populate the raster view");
        assertSame(displayed, project.getLayer("city"));
        assertTrue(project.getLayers().containsKey("city"));
        assertEquals(1, project.getCityParams().orElseThrow().seed());
        assertEquals(150, displayed.nCols);
        assertEquals(150, displayed.nRows);
        CityParams generatedParams = project.getCityParams().orElseThrow();
        assertEquals(150, generatedParams.widthMetres());
        assertEquals(150, generatedParams.heightMetres());
        assertEquals(1, generatedParams.cellSize());
        assertEquals(2, generatedParams.streetWidth());
    }

    @Test
    void restoredParametersRoundTripThroughTheGeneratorControls() throws Exception {
        CityParams expected = new CityParams(4.5, 3.5, 1.5, 1, 0, 9031,
                CityParams.SeedStyle.RELAXED, 0.2, 3, 0.125, true,
                CityParams.HeightMode.CITY_CENTER_FALLOFF, 6, 21, 1.5, 3, 60);
        AtomicReference<CityParams> actual = new AtomicReference<>();

        SwingUtilities.invokeAndWait(() -> {
            GeneratorPanel panel = new GeneratorPanel();
            panel.setParams(expected);
            actual.set(panel.getParams());
        });

        assertEquals(expected, actual.get());
    }

    @Test
    void blockParametersAreVisibleOnlyForTheirSeedStyle() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            GeneratorPanel panel = new GeneratorPanel();
            JLabel jitterLabel = findLabel(panel, "Jitter");
            JTextField jitterField = findTextField(panel, "jitter");
            JLabel lloydLabel = findLabel(panel, "Lloyd iterations");
            JTextField lloydField = findTextField(panel, "lloydIterations");

            assertTrue(jitterLabel.isVisible());
            assertTrue(jitterField.isVisible());
            assertFalse(lloydLabel.isVisible());
            assertFalse(lloydField.isVisible());

            panel.setParams(params(CityParams.SeedStyle.RELAXED));
            assertFalse(jitterLabel.isVisible());
            assertFalse(jitterField.isVisible());
            assertTrue(lloydLabel.isVisible());
            assertTrue(lloydField.isVisible());

            panel.setParams(params(CityParams.SeedStyle.RANDOM));
            assertFalse(jitterLabel.isVisible());
            assertFalse(jitterField.isVisible());
            assertFalse(lloydLabel.isVisible());
            assertFalse(lloydField.isVisible());
        });
    }

    private static CityParams params(CityParams.SeedStyle seedStyle) {
        return new CityParams(4, 4, 1, 1, 1, 1, seedStyle, 0.2, 2, 0.1, true,
                CityParams.HeightMode.CONSTANT, 3, 0, 0, 3, 6);
    }

    private static JLabel findLabel(Container container, String text) {
        for (Component component : container.getComponents()) {
            if (component instanceof JLabel label && text.equals(label.getText())) {
                return label;
            }
            if (component instanceof Container child) {
                JLabel found = findLabel(child, text);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private static JTextField findTextField(Container container, String name) {
        for (Component component : container.getComponents()) {
            if (component instanceof JTextField field && name.equals(field.getName())) {
                return field;
            }
            if (component instanceof Container child) {
                JTextField found = findTextField(child, name);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private static JButton findButton(Container container, String text) {
        for (Component component : container.getComponents()) {
            if (component instanceof JButton button && text.equals(button.getText())) {
                return button;
            }
            if (component instanceof Container child) {
                JButton found = findButton(child, text);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }
}
