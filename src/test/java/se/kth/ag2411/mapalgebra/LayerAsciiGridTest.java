package se.kth.ag2411.mapalgebra;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class LayerAsciiGridTest {

    @TempDir
    Path tempDirectory;

    @Test
    void readsCaseInsensitiveHeadersCenterOriginsAndWrappedRows() throws IOException {
        Path grid = tempDirectory.resolve("wrapped.asc");
        Files.write(grid, (
                "NCOLS 3\n"
                + "NROWS 2\n"
                + "XLLCENTER 10\n"
                + "YLLCENTER 20\n"
                + "CELLSIZE 2\n"
                + "NODATA_VALUE -9999\n"
                + "1 2\n"
                + "3 4 5 6\n").getBytes(StandardCharsets.UTF_8));

        Layer layer = new Layer("wrapped", grid.toString());

        assertEquals(9.0, layer.origin[0]);
        assertEquals(19.0, layer.origin[1]);
        assertEquals(1.0, layer.values[0][0]);
        assertEquals(3.0, layer.values[0][2]);
        assertEquals(4.0, layer.values[1][0]);
        assertEquals(6.0, layer.values[1][2]);
    }

    @Test
    void writesConfiguredDecimalsUsingRootLocaleAndReadsBackFractionalMetadata() throws IOException {
        Path grid = tempDirectory.resolve("fractional.asc");
        Locale previousLocale = Locale.getDefault();
        try {
            Locale.setDefault(Locale.GERMANY);
            Layer layer = new Layer("fractional", 1, 2, new double[]{1.25, 2.5}, 0.5, -9999.5);
            layer.values[0][0] = 3.14159;
            layer.values[0][1] = -9999.5;

            layer.save(grid.toString(), 3);

            String saved = new String(Files.readAllBytes(grid), StandardCharsets.UTF_8);
            assertTrue(saved.contains("xllcorner     1.250"));
            assertTrue(saved.contains("3.142 -9999.500"));
            Layer loaded = new Layer("loaded", grid.toString());
            assertEquals(1.25, loaded.origin[0]);
            assertEquals(2.5, loaded.origin[1]);
            assertEquals(3.142, loaded.values[0][0]);
            assertEquals(-9999.5, loaded.nullValue);
        } finally {
            Locale.setDefault(previousLocale);
        }
    }

    @Test
    void reportsMalformedGridWithFileAndLine() throws IOException {
        Path grid = tempDirectory.resolve("short.asc");
        Files.write(grid, (
                "ncols 2\n"
                + "nrows 2\n"
                + "xllcorner 0\n"
                + "yllcorner 0\n"
                + "cellsize 1\n"
                + "NODATA_value -1\n"
                + "1 2 3\n").getBytes(StandardCharsets.UTF_8));

        IllegalArgumentException error = assertThrows(
                IllegalArgumentException.class, () -> new Layer("short", grid.toString()));

        assertTrue(error.getMessage().contains(grid.toString()));
        assertTrue(error.getMessage().contains("expected 4 cell values but found 3"));
    }

    @Test
    void extremaIgnoreNodataAndReturnNanWhenGridHasNoDataOnly() {
        Layer layer = new Layer("values", 2, 2, new double[]{0, 0}, 1, -9999);
        layer.values[0] = new double[]{-9999, 8};
        layer.values[1] = new double[]{3, Double.NaN};

        assertEquals(3, layer.getMin());
        assertEquals(8, layer.getMax());

        layer.values[0] = new double[]{-9999, Double.NaN};
        layer.values[1] = new double[]{-9999, -9999};
        assertTrue(Double.isNaN(layer.getMin()));
        assertTrue(Double.isNaN(layer.getMax()));
        layer.toImage();
    }

    @Test
    void copyBlankAndSumHelpersPreserveMetadataAndNodata() {
        Layer first = new Layer("first", 1, 2, new double[]{4, 5}, 2, -9999);
        first.values[0] = new double[]{2, -9999};
        Layer copy = first.copy("copy");
        Layer blank = Layer.blankLike(first, "blank");

        assertNotSame(first.values, copy.values);
        assertNotSame(first.values[0], copy.values[0]);
        assertEquals("copy", copy.name);
        assertEquals(-9999, blank.values[0][0]);

        Layer second = new Layer("second", 1, 2, new double[]{4, 5}, 2, -1);
        second.values[0] = new double[]{5, 6};
        Layer sum = first.sum(second);
        assertEquals(7, sum.values[0][0]);
        assertEquals(-9999, sum.values[0][1]);
    }
}
