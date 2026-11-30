package se.kth.ag2411.mapalgebra;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class LloydRelaxationTest {

    @Test
    void movesSeedsToTheirRegionCentroidsAndKeepsIds() {
        Layer domain = new Layer("domain", 1, 5, new double[]{0, 0}, 1, -9999);
        Layer seeds = new Layer("seeds", 1, 5, new double[]{0, 0}, 1, -9999);
        domain.values[0] = new double[]{1, 1, 1, 1, 1};
        seeds.values[0] = new double[]{10, -9999, -9999, -9999, 20};

        Layer relaxed = LloydRelaxation.relax(seeds, domain, 1);

        assertEquals(-9999.0, relaxed.values[0][0]);
        assertEquals(10.0, relaxed.values[0][1]);
        assertEquals(-9999.0, relaxed.values[0][2]);
        assertEquals(20.0, relaxed.values[0][3]);
        assertEquals(-9999.0, relaxed.values[0][4]);
    }

    @Test
    void usesIterationArgumentAndPreservesNodataDomainCells() {
        Layer domain = new Layer("domain", 1, 5, new double[]{0, 0}, 1, -1);
        Layer seeds = new Layer("seeds", 1, 5, new double[]{0, 0}, 1, -9999);
        domain.values[0] = new double[]{1, 1, 1, -1, 1};
        seeds.values[0] = new double[]{4, -9999, -9999, -9999, 8};

        Layer relaxed = LloydRelaxation.relax(seeds, domain, 2);

        assertEquals(4.0, relaxed.values[0][1]);
        assertEquals(-1.0, relaxed.values[0][3]);
        assertEquals(8.0, relaxed.values[0][4]);
    }

    @Test
    void rejectsNegativeIterationsAndSitesOutsideDomain() {
        Layer domain = new Layer("domain", 1, 2, new double[]{0, 0}, 1, -1);
        Layer seeds = new Layer("seeds", 1, 2, new double[]{0, 0}, 1, -9999);
        domain.values[0] = new double[]{1, -1};
        seeds.values[0] = new double[]{-9999, 7};

        assertThrows(IllegalArgumentException.class, () -> LloydRelaxation.relax(seeds, domain, -1));
        assertThrows(IllegalArgumentException.class, () -> LloydRelaxation.relax(seeds, domain, 1));
    }
}
