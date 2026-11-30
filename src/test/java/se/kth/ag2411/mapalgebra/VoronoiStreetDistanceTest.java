package se.kth.ag2411.mapalgebra;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class VoronoiStreetDistanceTest {

    @Test
    void createsDistanceAndNearestSiteIdLayersAndPreservesNodataTargets() {
        Layer sites = new Layer("streets", 3, 3, new double[]{10, 20}, 5, -9999);
        sites.values[0] = new double[]{10, -9999, -9999};
        sites.values[1] = new double[]{-9999, -9999, -9999};
        sites.values[2] = new double[]{-9999, -9999, 20};

        VoronoiStreetDistance.Result result = VoronoiStreetDistance.compute(
                sites, "street distance", "block id");

        assertEquals("street distance", result.distanceLayer.name);
        assertEquals("block id", result.blockIdLayer.name);
        assertEquals(0.0, result.distanceLayer.values[0][0]);
        assertEquals(0.0, result.distanceLayer.values[2][2]);
        assertEquals(10.0, result.blockIdLayer.values[0][0]);
        assertEquals(20.0, result.blockIdLayer.values[2][2]);
        assertEquals(-9999.0, result.distanceLayer.values[0][1]);
        assertEquals(-9999.0, result.blockIdLayer.values[0][1]);
    }

    @Test
    void treatsEachValidCellAsASiteAndPreservesNodataMask() {
        Layer sites = new Layer("sites", 1, 3, new double[]{0, 0}, 1, -1);
        sites.values[0] = new double[]{7, -1, 9};

        VoronoiStreetDistance.Result result = VoronoiStreetDistance.compute(sites);

        assertEquals(7.0, result.blockIdLayer.values[0][0]);
        assertEquals(9.0, result.blockIdLayer.values[0][2]);
        assertEquals(0.0, result.distanceLayer.values[0][0]);
        assertEquals(0.0, result.distanceLayer.values[0][2]);
        assertEquals(-1.0, result.blockIdLayer.values[0][1]);
        assertEquals(-1.0, result.distanceLayer.values[0][1]);
    }

    @Test
    void leavesOutputsNodataWhenThereAreNoSites() {
        Layer sites = new Layer("empty", 1, 2, new double[]{0, 0}, 1, -1);
        sites.values[0] = new double[]{-1, Double.NaN};

        VoronoiStreetDistance.Result result = VoronoiStreetDistance.compute(sites);

        assertEquals(-1.0, result.distanceLayer.values[0][0]);
        assertEquals(-1.0, result.blockIdLayer.values[0][1]);
    }

    @Test
    void rejectsNullInput() {
        assertThrows(IllegalArgumentException.class, () -> VoronoiStreetDistance.compute(null));
    }
}
