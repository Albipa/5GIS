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
