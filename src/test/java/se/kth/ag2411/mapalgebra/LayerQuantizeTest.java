package se.kth.ag2411.mapalgebra;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class LayerQuantizeTest {

    @Test
    void quantizesValidCellsIntoEqualWidthClassesAndPreservesNodata() {
        Layer combined = new Layer("combined", 1, 7, new double[]{0, 0}, 1, -9999);
        combined.values[0] = new double[]{-9999, 0, 2, 4, 6, 8, 10};

        Layer quantized = combined.quantize(5, "classes");

        assertEquals(-9999.0, quantized.values[0][0]);
        assertEquals(1.0, quantized.values[0][1]);
        assertEquals(2.0, quantized.values[0][2]);
        assertEquals(3.0, quantized.values[0][3]);
        assertEquals(4.0, quantized.values[0][4]);
        assertEquals(5.0, quantized.values[0][5]);
        assertEquals(5.0, quantized.values[0][6]);
    }

    @Test
    void assignsConstantValidSurfaceToFirstClassAndKeepsAllNodataAsNodata() {
        Layer constant = new Layer("constant", 1, 2, new double[]{0, 0}, 1, -1);
        constant.values[0] = new double[]{3, 3};
        assertEquals(1.0, constant.quantize(5, "constant classes").values[0][1]);

        Layer empty = new Layer("empty", 1, 2, new double[]{0, 0}, 1, -1);
        empty.values[0] = new double[]{-1, Double.NaN};
        Layer quantizedEmpty = empty.quantize(5, "empty classes");
        assertEquals(-1.0, quantizedEmpty.values[0][0]);
        assertEquals(-1.0, quantizedEmpty.values[0][1]);
    }

    @Test
    void rejectsNonPositiveClassCounts() {
        Layer layer = new Layer("layer", 1, 1, new double[]{0, 0}, 1, -1);
        assertThrows(IllegalArgumentException.class, () -> layer.quantize(0, "invalid"));
    }

    @Test
    void combinesTerrainAndBuildingsWithLegacySumBeforeQuantizing() {
        Layer terrain = new Layer("terrain", 1, 3, new double[]{0, 0}, 1, -9999);
        Layer buildings = new Layer("buildings", 1, 3, new double[]{0, 0}, 1, -9999);
        terrain.values[0] = new double[]{0, 2, -9999};
        buildings.values[0] = new double[]{1, 2, 4};

        Layer combined = terrain.sum(buildings, "combined surface");
        Layer quantized = combined.quantize(2, "surface classes");

        assertEquals(1.0, combined.values[0][0]);
        assertEquals(4.0, combined.values[0][1]);
        assertEquals(-9999.0, combined.values[0][2]);
        assertEquals(1.0, quantized.values[0][0]);
        assertEquals(2.0, quantized.values[0][1]);
        assertEquals(-9999.0, quantized.values[0][2]);
    }
}
