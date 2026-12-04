package signalplanner;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;
import java.util.OptionalLong;

/**
 * All siting algorithms: find candidates, compute coverage, select the best K.
 * Works on a single elevation raster for now (no population yet).
 */
public class SitePlanner {

    record TargetPlan(List<Station> stations, double coveredPercent, boolean targetReached, boolean hasValidCells) {}

    private record GreedySelection(List<Station> stations, long coveredCells) {}

    private double antennaHeight;
    private double radius;

    public SitePlanner(double antennaHeight, double radius) {
        this.antennaHeight = antennaHeight;
        this.radius = radius;
    }

    /** Step 1: find rooftop cells with no higher neighbor among the surrounding eight cells. */
    public List<Station> findCandidates(Layer elevation) {
        List<Station> candidates = new ArrayList<>();
        int rows = elevation.getNRows();
        int cols = elevation.getNCols();
        double noData = elevation.getNoData();

        for (int row = 0; row < rows; row++) {
            boolean hasRowAbove = row > 0;
            boolean hasRowBelow = row + 1 < rows;
            for (int col = 0; col < cols; col++) {
                double height = elevation.getValue(row, col);
                if (!(height > 0) || height == noData) {
                    continue;
                }

                boolean hasLeft = col > 0;
                boolean hasRight = col + 1 < cols;
                if ((hasLeft && isHigher(elevation.getValue(row, col - 1), height, noData))
                        || (hasRight && isHigher(elevation.getValue(row, col + 1), height, noData))) {
                    continue;
                }

                int firstCol = hasLeft ? col - 1 : col;
                int lastCol = hasRight ? col + 1 : col;
                if ((hasRowAbove && hasHigherCell(elevation, row - 1, firstCol, lastCol, height, noData))
                        || (hasRowBelow && hasHigherCell(elevation, row + 1, firstCol, lastCol, height, noData))) {
                    continue;
                }

                candidates.add(new Station(row, col, height, antennaHeight, radius));
            }
        }
        return candidates;
    }

    private static boolean hasHigherCell(Layer elevation, int row, int firstCol, int lastCol,
                                         double height, double noData) {
        for (int col = firstCol; col <= lastCol; col++) {
            if (isHigher(elevation.getValue(row, col), height, noData)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isHigher(double neighbor, double height, double noData) {
        return neighbor > height && neighbor != noData;
    }

    /** Step 2: line-of-sight coverage for one station; fills station.coverage. */
    public void computeCoverage(Station station, Layer elevation) {
        int rows = elevation.getNRows();
        int cols = elevation.getNCols();
        boolean[][] coverage = new boolean[rows][cols];
        station.setCoverage(coverage);
        int stationRow = station.getRow();
        int stationCol = station.getCol();
        double radiusInCells = station.getRadius() / elevation.getCellSize();
        if (!(radiusInCells >= 0) || stationRow < 0 || stationRow >= rows
                || stationCol < 0 || stationCol >= cols
                || elevation.isNoData(stationRow, stationCol)
                || Double.isNaN(elevation.getValue(stationRow, stationCol))) {
            station.setCoveredCells(0);
            return;
        }

        int reach = (int) radiusInCells;
        int firstRow = Math.max(0, stationRow - reach);
        int lastRow = stationRow + Math.min(reach, rows - 1 - stationRow);
        int firstCol = Math.max(0, stationCol - reach);
        int lastCol = stationCol + Math.min(reach, cols - 1 - stationCol);
        double radiusSquared = radiusInCells * radiusInCells;
        double antennaElevation = station.getAntennaElevation();
        double noData = elevation.getNoData();
        int count = 0;

        for (int row = firstRow; row <= lastRow; row++) {
            double rowOffset = row - stationRow;
            double rowDistanceSquared = rowOffset * rowOffset;
            boolean[] coveredRow = coverage[row];
            for (int col = firstCol; col <= lastCol; col++) {
                double colOffset = col - stationCol;
                if (rowDistanceSquared + colOffset * colOffset > radiusSquared) {
                    continue;
                }
                double targetElevation = elevation.getValue(row, col);
                if (isValidElevation(targetElevation, noData)
                        && hasLineOfSight(elevation, noData, stationRow, stationCol, antennaElevation,
                                row, col, targetElevation)) {
                    coveredRow[col] = true;
                    count++;
                }
            }
        }
        station.setCoveredCells(count);
    }

    private static boolean hasLineOfSight(Layer elevation, double noData, int row, int col,
            double antennaElevation, int targetRow, int targetCol, double targetElevation) {
        int rowDelta = targetRow - row;
        int colDelta = targetCol - col;
        int rowDistance = Math.abs(rowDelta);
        int colDistance = Math.abs(colDelta);
        int rowStep = Integer.signum(rowDelta);
        int colStep = Integer.signum(colDelta);

        // Express grid crossings on a shared integer scale so exact corner ties advance both axes.
        long rowInterval = 2L * Math.max(1, colDistance);
        long colInterval = 2L * Math.max(1, rowDistance);
        long nextRowCrossing = rowDistance == 0 ? Long.MAX_VALUE : rowInterval / 2;
        long nextColCrossing = colDistance == 0 ? Long.MAX_VALUE : colInterval / 2;
        double rayLength = rowInterval * (double) Math.max(1, rowDistance);
        double rise = targetElevation - antennaElevation;

        while (row != targetRow || col != targetCol) {
            long entry = Math.min(nextRowCrossing, nextColCrossing);
            if (nextRowCrossing == entry) {
                row += rowStep;
                nextRowCrossing += rowInterval;
            }
            if (nextColCrossing == entry) {
                col += colStep;
                nextColCrossing += colInterval;
            }
            if (row == targetRow && col == targetCol) {
                return true;
            }

            double surface = elevation.getValue(row, col);
            // A flat cell can block the ray at its lowest point inside the cell.
            long lowestPoint = rise >= 0 ? entry : Math.min(nextRowCrossing, nextColCrossing);
            if (surface != noData && (surface - antennaElevation) * rayLength > rise * lowestPoint) {
                return false;
            }
        }
        return true;
    }

    /** Step 3: greedily select K stations that together cover the most cells. */
    public List<Station> selectBest(List<Station> candidates, int k) {
        int rounds = Math.max(0, Math.min(k, candidates.size()));
        return selectGreedy(candidates, rounds, OptionalLong.empty()).stations();
    }

    /** Selects a greedy prefix that reaches the target or exhausts all additional coverage. */
    TargetPlan selectForCoverage(List<Station> candidates, Layer elevation, double targetPercent) {
        if (!(targetPercent > 0 && targetPercent <= 100)) {
            throw new IllegalArgumentException("Target coverage must be greater than 0% and at most 100%.");
        }

        long validCells = 0;
        double noData = elevation.getNoData();
        for (int row = 0; row < elevation.getNRows(); row++) {
            for (int col = 0; col < elevation.getNCols(); col++) {
                if (isValidElevation(elevation.getValue(row, col), noData)) {
                    validCells++;
                }
            }
        }
        if (validCells == 0) {
            return new TargetPlan(List.of(), 0.0, false, false);
        }

        // Round up to a whole cell so a displayed percentage cannot decide whether the target was met.
        long requiredCells = BigDecimal.valueOf(targetPercent).movePointLeft(2)
                .multiply(BigDecimal.valueOf(validCells)).setScale(0, RoundingMode.CEILING).longValueExact();
        GreedySelection result = selectGreedy(candidates, candidates.size(), OptionalLong.of(requiredCells));
        double coveredPercent = result.coveredCells() * 100.0 / validCells;
        return new TargetPlan(result.stations(), coveredPercent, result.coveredCells() >= requiredCells, true);
    }

    private GreedySelection selectGreedy(List<Station> candidates, int rounds, OptionalLong targetCells) {
        List<Station> selected = new ArrayList<>();
        if (rounds == 0) {
            return new GreedySelection(selected, 0);
        }

        Station[] stations = candidates.toArray(new Station[0]);
        BitSet[] remainingCoverage = new BitSet[stations.length];
        int[] gains = new int[stations.length];
        for (int i = 0; i < stations.length; i++) {
            BitSet cells = new BitSet();
            boolean[][] coverage = stations[i].getCoverage();
            if (coverage != null) {
                int rowStart = 0;
                for (boolean[] row : coverage) {
                    for (int col = 0; col < row.length; col++) {
                        if (row[col]) {
                            cells.set(rowStart + col);
                        }
                    }
                    rowStart += row.length;
                }
            }
            remainingCoverage[i] = cells;
            gains[i] = cells.cardinality();
        }

        BitSet covered = new BitSet();
        long coveredCells = 0;
        long coverageGoal = targetCells.orElse(Long.MAX_VALUE);
        for (int round = 0; round < rounds && coveredCells < coverageGoal; round++) {
            int bestIndex = -1;
            int bestGain = targetCells.isPresent() ? 0 : -1;
            for (int i = 0; i < stations.length; i++) {
                // Gains can only decrease, so a cached gain can rule out a candidate.
                if (gains[i] <= bestGain) {
                    continue;
                }
                if (round > 0) {
                    remainingCoverage[i].andNot(covered);
                    gains[i] = remainingCoverage[i].cardinality();
                }
                if (gains[i] > bestGain) {
                    bestIndex = i;
                    bestGain = gains[i];
                }
            }
            if (bestIndex < 0) {
                break;
            }
            selected.add(stations[bestIndex]);
            covered.or(remainingCoverage[bestIndex]);
            coveredCells += bestGain;
            gains[bestIndex] = -1;
        }
        return new GreedySelection(selected, coveredCells);
    }

    /** Builds a coverage map: 1 = covered, 0 = not covered. */
    public Layer coverageMap(List<Station> selected, Layer elevation) {
        Layer map = new Layer("coverage", elevation);
        int rows = elevation.getNRows();
        int cols = elevation.getNCols();
        for (Station station : selected) {
            boolean[][] coverage = station.getCoverage();
            if (coverage == null) {
                continue;
            }
            for (int row = 0; row < rows; row++) {
                boolean[] coveredRow = coverage[row];
                for (int col = 0; col < cols; col++) {
                    if (coveredRow[col]) {
                        map.setValue(row, col, 1);
                    }
                }
            }
        }
        return map;
    }

    /** Percentage of (non-NoData) cells covered by the selected stations. */
    public double coveredPercent(List<Station> selected, Layer elevation) {
        boolean[][][] masks = new boolean[selected.size()][][];
        int maskCount = 0;
        for (Station station : selected) {
            boolean[][] coverage = station.getCoverage();
            if (coverage != null) {
                masks[maskCount++] = coverage;
            }
        }
        if (maskCount == 0) {
            return 0.0;
        }

        int rows = elevation.getNRows();
        int cols = elevation.getNCols();
        double noData = elevation.getNoData();
        boolean[][] maskRows = new boolean[maskCount][];
        long valid = 0;
        long covered = 0;
        for (int row = 0; row < rows; row++) {
            for (int i = 0; i < maskCount; i++) {
                maskRows[i] = masks[i][row];
            }
            for (int col = 0; col < cols; col++) {
                double height = elevation.getValue(row, col);
                if (!isValidElevation(height, noData)) {
                    continue;
                }
                valid++;
                for (boolean[] maskRow : maskRows) {
                    if (maskRow[col]) {
                        covered++;
                        break;
                    }
                }
            }
        }
        return valid == 0 ? 0.0 : covered * 100.0 / valid;
    }

    private static boolean isValidElevation(double height, double noData) {
        return height != noData && !Double.isNaN(height);
    }
}
