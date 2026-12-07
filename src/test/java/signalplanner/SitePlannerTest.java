package signalplanner;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import kth.gis5g.generator.Raster;

class SitePlannerTest {
    private final SitePlanner planner = new SitePlanner(10, 50);

    @Test
    void targetStopsAtTheFirstGreedyPrefixThatCoversEightyPercentOfValidCells() {
        Layer elevation = elevation(5, 5, 5, 5, 0, -9999, Double.NaN);
        Station first = station(0, true, true, true, false, false, false, false);
        Station second = station(3, false, false, true, true, false, false, false);
        Station redundant = station(1, false, true, false, false, false, false, false);
        List<Station> candidates = List.of(first, second, redundant);

        SitePlanner.TargetPlan plan = planner.selectForCoverage(candidates, elevation, 80);

        assertTrue(plan.targetReached());
        assertEquals(80.0, plan.coveredPercent());
        assertEquals(List.of(first, second), plan.stations());
        assertEquals(List.of(first), planner.selectForCoverage(candidates, elevation, 60).stations());
        assertEquals(candidates, planner.selectBest(candidates, 3));
    }

    @Test
    void unreachableTargetReportsMaximumCoverageWithoutAddingRedundantStations() {
        Layer elevation = elevation(5, 5, 0, 0, 0);
        Station first = station(0, true, true, true, true, false);
        Station redundant = station(1, false, true, true, false, false);

        SitePlanner.TargetPlan plan = planner.selectForCoverage(List.of(first, redundant), elevation, 80.01);

        assertFalse(plan.targetReached());
        assertEquals(80.0, plan.coveredPercent());
        assertEquals(List.of(first), plan.stations());
    }

    @Test
    void mapWithoutValidCellsCannotBeEvaluated() {
        SitePlanner.TargetPlan plan = planner.selectForCoverage(List.of(), elevation(-9999, Double.NaN), 80);

        assertFalse(plan.hasValidCells());
        assertFalse(plan.targetReached());
        assertTrue(plan.stations().isEmpty());
    }

    @Test
    void importedCoverageIsTheStartingPointForBothPlanningModes() {
        Layer elevation = elevation(5, 5, 5, 5, 5, 5, 5, 5);
        SitePlanner shortRangePlanner = new SitePlanner(10, 2);
        Station existing = new Station(0, 1, 5, 10, 2);
        List<Station> imported = List.of(existing);

        var baseline = shortRangePlanner.planBest(elevation, 0, 1, imported, null, null);
        assertEquals(imported, baseline.stations());
        assertEquals(4, baseline.coveredMask().cardinality());
        assertEquals(50.0, baseline.coveredPercent());

        var expanded = shortRangePlanner.planBest(elevation, 1, 1, imported, null, null);
        assertEquals(List.of(1, 5), expanded.stations().stream().map(Station::getCol).toList());
        assertEquals(100.0, expanded.coveredPercent());

        var target = shortRangePlanner.planForCoverage(elevation, 1, 50, imported, null, null);
        assertTrue(target.targetReached());
        assertEquals(imported, target.stations());
        assertEquals(baseline.coveredMask(), target.coveredMask());

        var higherTarget = shortRangePlanner.planForCoverage(elevation, 1, 100, imported, null, null);
        assertTrue(higherTarget.targetReached());
        assertEquals(List.of(1, 5), higherTarget.stations().stream().map(Station::getCol).toList());

        var all = shortRangePlanner.planBest(elevation, 8, 1, imported, null, null);
        assertEquals(8, all.stations().size());
        assertEquals(8, all.stations().stream().map(Station::getCol).distinct().count());
    }

    @Test
    void optimizedWindowCoverageMatchesReferenceOnFlatAndObstructedRasters() {
        assertOptimizedMatchesReference(new double[][]{
                {5, 5, 5, 5, 5, 5, 5},
                {5, 5, 5, 5, 5, 5, 5},
                {5, 5, 5, 5, 5, 5, 5},
                {5, 5, 5, 5, 5, 5, 5},
                {5, 5, 5, 5, 5, 5, 5},
                {5, 5, 5, 5, 5, 5, 5},
                {5, 5, 5, 5, 5, 5, 5}});
        assertOptimizedMatchesReference(new double[][]{
                {5, 5, 5, 5, 5, 5, 5},
                {5, 5, 5, 5, 5, 5, 5},
                {5, 5, 30, 5, 5, 5, 5},
                {5, 5, 5, 5, 5, 5, 5},
                {5, 5, 5, 5, 5, 5, 5},
                {5, 5, 5, 5, 5, 5, 5},
                {5, 5, 5, 5, 5, 5, 5}});
    }

    private static void assertOptimizedMatchesReference(double[][] heights) {
        var source = new se.kth.ag2411.mapalgebra.Layer(
                "elevation", heights.length, heights[0].length, new double[]{0, 0}, 1, -9999);
        for (int row = 0; row < heights.length; row++) {
            for (int col = 0; col < heights[row].length; col++) {
                source.values[row][col] = heights[row][col];
            }
        }
        Layer elevation = new Layer(Raster.fromLayer(source));
        SitePlanner reference = new SitePlanner(10, 3);
        List<Station> referenceCandidates = reference.findCandidates(elevation);
        for (Station station : referenceCandidates) {
            reference.computeCoverage(station, elevation);
        }
        List<Station> expected = reference.selectBest(referenceCandidates, 3);
        double expectedCoverage = reference.coveredPercent(expected, elevation);
        java.util.BitSet expectedMask = new java.util.BitSet(elevation.getNRows() * elevation.getNCols());
        for (Station station : expected) {
            boolean[][] mask = station.getCoverage();
            for (int row = 0; row < elevation.getNRows(); row++) {
                for (int col = 0; col < elevation.getNCols(); col++) {
                    if (mask[row][col]) {
                        expectedMask.set(row * elevation.getNCols() + col);
                    }
                }
            }
        }

        SitePlanner optimized = new SitePlanner(10, 3);
        SitePlanner.OptimizedPlan actual = optimized.planBest(
                elevation, 3, 1, () -> { }, ignored -> { });

        assertEquals(expected.stream().map(station -> station.getRow() + ":" + station.getCol()).toList(),
                actual.stations().stream().map(station -> station.getRow() + ":" + station.getCol()).toList());
        assertEquals(expectedCoverage, actual.coveredPercent());
        assertEquals(expectedMask, actual.coveredMask());

        SitePlanner.TargetPlan referenceTarget =
                reference.selectForCoverage(referenceCandidates, elevation, 75);
        SitePlanner.OptimizedPlan optimizedTarget =
                optimized.planForCoverage(elevation, 1, 75, () -> { }, ignored -> { });
        assertEquals(referenceTarget.stations().stream()
                        .map(station -> station.getRow() + ":" + station.getCol()).toList(),
                optimizedTarget.stations().stream()
                        .map(station -> station.getRow() + ":" + station.getCol()).toList());
        assertEquals(referenceTarget.coveredPercent(), optimizedTarget.coveredPercent());
    }

    private static Layer elevation(double... heights) {
        var source = new se.kth.ag2411.mapalgebra.Layer("elevation", 1, heights.length, new double[]{0, 0}, 1, -9999);
        source.values[0] = heights;
        return new Layer(Raster.fromLayer(source));
    }

    private static Station station(int column, boolean... coverage) {
        Station station = new Station(0, column, 5, 10, 50);
        station.setCoverage(new boolean[][]{coverage});
        return station;
    }
}
