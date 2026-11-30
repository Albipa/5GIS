package signalplanner;

import java.util.ArrayList;
import java.util.List;

/**
 * All siting algorithms: find candidates, compute coverage, select the best K.
 * Works on a single elevation raster for now (no population yet).
 */
public class SitePlanner {

    private double antennaHeight;
    private double range;

    public SitePlanner(double antennaHeight, double range) {
        this.antennaHeight = antennaHeight;
        this.range = range;
    }

    /** Step 1: find candidate sites in the elevation raster (e.g. local high points). */
    public List<Station> findCandidates(Layer elevation) {
        List<Station> candidates = new ArrayList<>();
        // TODO: loop over cells, pick candidate cells, then:
        // candidates.add(new Station(row, col, elevation.getValue(row, col), antennaHeight, range));
        return candidates;
    }

    /** Step 2: line-of-sight coverage for one station; fills station.coverage. */
    public void computeCoverage(Station station, Layer elevation) {
        boolean[][] coverage = new boolean[elevation.getNRows()][elevation.getNCols()];
        // TODO: for each cell within range, check line of sight from station.getAntennaElevation()
        station.setCoverage(coverage);
        // TODO: station.setCoveredCells(count);
    }

    /** Step 3: greedily select K stations that together cover the most cells. */
    public List<Station> selectBest(List<Station> candidates, int k) {
        List<Station> selected = new ArrayList<>();
        // TODO: K rounds; each round pick the candidate that adds the most newly covered cells
        return selected;
    }

    /** Builds a coverage map: 1 = covered, 0 = not covered. */
    public Layer coverageMap(List<Station> selected, Layer elevation) {
        Layer map = new Layer("coverage", elevation);
        // TODO: set cells covered by any selected station to 1
        return map;
    }

    /** Percentage of (non-NoData) cells covered by the selected stations. */
    public double coveredPercent(List<Station> selected, Layer elevation) {
        // TODO: covered cells / valid cells * 100
        return 0.0;
    }
}
