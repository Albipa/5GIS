package kth.gis5g.view;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.awt.Color;
import java.awt.image.BufferedImage;

import org.junit.jupiter.api.Test;

import se.kth.ag2411.mapalgebra.Layer;

class ColorRampTest {

    @Test
    void mapsStreetAndHeightEndpointsAndKeepsNodataTransparent() {
        Layer city = new Layer("city", 1, 4, new double[]{0, 0}, 1, -9999);
        city.values[0] = new double[]{0, 3, 9, -9999};
        ColorRamp ramp = new ColorRamp(3, 9);

        BufferedImage image = ramp.render(city);

        assertEquals(ramp.streetColor().getRGB(), image.getRGB(0, 0));
        assertEquals(ramp.lowHeightColor().getRGB(), image.getRGB(1, 0));
        assertEquals(ramp.highHeightColor().getRGB(), image.getRGB(2, 0));
        assertEquals(0, new Color(image.getRGB(3, 0), true).getAlpha());
    }

    @Test
    void derivesPositiveHeightRangeIgnoringStreetAndNodataCells() {
        Layer city = new Layer("city", 1, 4, new double[]{0, 0}, 1, -9999);
        city.values[0] = new double[]{0, 6, 12, -9999};

        ColorRamp ramp = ColorRamp.forRaster(city);

        assertEquals(6, ramp.minimumHeight());
        assertEquals(12, ramp.maximumHeight());
    }
}
