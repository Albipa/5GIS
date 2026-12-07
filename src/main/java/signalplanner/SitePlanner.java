package signalplanner;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.HashSet;
import java.util.List;
import java.util.OptionalLong;
import java.util.Set;
import java.util.function.IntConsumer;

/**
 * All siting algorithms: find candidates, compute coverage, select the best K.
 * Works on a single elevation raster for now (no population yet).
 */
public class SitePlanner {

    record TargetPlan(List<Station> stations, double coveredPercent, boolean targetReached, boolean hasValidCells) {}

    private record GreedySelection(List<Station> stations, long coveredCells) {}
    record OptimizedPlan(List<Station> stations, BitSet coveredMask, double coveredPercent,
            boolean targetReached, boolean hasValidCells) {}

    @FunctionalInterface
    interface CancellationCheck {
        void check();
    }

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

    OptimizedPlan planBest(Layer elevation, int k, int stride,
            CancellationCheck cancellation, IntConsumer progress) {
        return planBest(elevation, k, stride, List.of(), cancellation, progress);
    }

    OptimizedPlan planBest(Layer elevation, int k, int stride, List<Station> existingStations,
            CancellationCheck cancellation, IntConsumer progress) {
        return plan(elevation, k, stride, existingStations, OptionalLong.empty(), -1, cancellation, progress);
    }

    OptimizedPlan planForCoverage(Layer elevation, int stride, double targetPercent,
            CancellationCheck cancellation, IntConsumer progress) {
        return planForCoverage(elevation, stride, targetPercent, List.of(), cancellation, progress);
    }

    OptimizedPlan planForCoverage(Layer elevation, int stride, double targetPercent, List<Station> existingStations,
            CancellationCheck cancellation, IntConsumer progress) {
        if (!(targetPercent > 0 && targetPercent <= 100)) {
            throw new IllegalArgumentException("Target coverage must be greater than 0% and at most 100%.");
        }
        if ((long) elevation.getNRows() * elevation.getNCols() > Integer.MAX_VALUE) {
            throw new IllegalArgumentException("Raster is too large for in-memory coverage indexing");
        }
        long validCells = countValidCells(elevation, cancellation);
        if (validCells == 0) {
            return new OptimizedPlan(List.of(), new BitSet(), 0, false, false);
        }
        long requiredCells = BigDecimal.valueOf(targetPercent).movePointLeft(2)
                .multiply(BigDecimal.valueOf(validCells)).setScale(0, RoundingMode.CEILING).longValueExact();
        return plan(elevation, Integer.MAX_VALUE, stride, existingStations, OptionalLong.of(requiredCells),
                validCells, cancellation, progress);
    }

    private OptimizedPlan plan(Layer elevation, int requestedStations, int stride,
            List<Station> existingStations, OptionalLong targetCells, long knownValidCells,
            CancellationCheck cancellation, IntConsumer progress) {
        int rows = elevation.getNRows();
        int cols = elevation.getNCols();
        long cellCount = (long) rows * cols;
        if (cellCount > Integer.MAX_VALUE) {
            throw new IllegalArgumentException("Raster is too large for in-memory coverage indexing");
        }
        if (stride < 1) {
            throw new IllegalArgumentException("Candidate stride must be at least 1");
        }
        int validCount = (int) (knownValidCells >= 0
                ? knownValidCells : countValidCells(elevation, cancellation));
        if (validCount == 0) {
            return new OptimizedPlan(List.of(), new BitSet((int) cellCount), 0, false, false);
        }

        double radiusInCells = radius / elevation.getCellSize();
        int reach = coverageReach(radiusInCells, rows, cols);
        int windowWidth = (int) Math.min((long) cols, 2L * reach + 1);
        int windowHeight = (int) Math.min((long) rows, 2L * reach + 1);
        BitSet covered = new BitSet((int) cellCount);
        BitSet scratch = new BitSet(windowWidth * windowHeight);
        List<Station> selected = new ArrayList<>(existingStations);
        long coveredCells = 0;
        for (int i = 0; i < existingStations.size(); i++) {
            checkCancelled(cancellation);
            Station station = existingStations.get(i);
            double stationRadiusInCells = station.getRadius() / elevation.getCellSize();
            int stationReach = coverageReach(stationRadiusInCells, rows, cols);
            int stationWindowWidth = (int) Math.min((long) cols, 2L * stationReach + 1);
            computeWindow(station, elevation, stationReach, stationRadiusInCells,
                    stationWindowWidth, scratch, cancellation);
            coveredCells += addUncoveredCells(scratch, stationWindowWidth, cols,
                    Math.max(0, station.getRow() - stationReach), Math.max(0, station.getCol() - stationReach), covered);
            if (progress != null) {
                progress.accept((int) ((i + 1L) * 5 / existingStations.size()));
            }
        }
        long coverageGoal = targetCells.orElse(Long.MAX_VALUE);
        if (requestedStations <= 0 || coveredCells >= coverageGoal) {
            return new OptimizedPlan(List.copyOf(selected), covered, coveredCells * 100.0 / validCount,
                    coveredCells >= coverageGoal, true);
        }

        Set<Integer> occupied = new HashSet<>();
        for (Station station : existingStations) {
            occupied.add(station.getRow() * cols + station.getCol());
        }
        int candidateCount = countCandidateIndexes(elevation, stride, occupied, cancellation, progress);
        int[] positions = new int[candidateCount];
        fillCandidateIndexes(elevation, stride, occupied, positions, cancellation, progress);
        long diskCellCount = candidateCount == 0 ? 0
                : Math.min(cellCount, countDiskCells(radiusInCells, reach, cols));
        int[] gains = new int[candidateCount];
        for (int candidate = 0; candidate < candidateCount; candidate++) {
            int position = positions[candidate];
            gains[candidate] = (int) candidateCoverageUpperBound(position / cols, position % cols,
                    rows, cols, reach, radiusInCells, diskCellCount);
        }
        int[] evaluatedRound = new int[candidateCount];
        Arrays.fill(evaluatedRound, -1);
        CandidateHeap heap = new CandidateHeap(positions, gains, cols);
        for (int candidate = 0; candidate < candidateCount; candidate++) {
            heap.add(candidate);
        }

        int round = 0;
        while (round < requestedStations && !heap.isEmpty() && coveredCells < coverageGoal) {
            checkCancelled(cancellation);
            int candidate = heap.peek();
            if (evaluatedRound[candidate] == round) {
                heap.remove();
                if (targetCells.isPresent() && gains[candidate] == 0) {
                    break;
                }
                int position = positions[candidate];
                int row = position / cols;
                int col = position % cols;
                Station station = new Station(row, col, elevation.getValue(row, col),
                        antennaHeight, radius);
                computeWindow(station, elevation, reach, radiusInCells,
                        windowWidth, scratch, cancellation);
                long newlyCovered = addUncoveredCells(scratch, windowWidth, cols,
                        rowBounds(row, reach, rows), colBounds(col, reach, cols), covered);
                coveredCells += newlyCovered;
                selected.add(station);
                round++;
                if (progress != null) {
                    progress.accept(20 + (int) Math.min(75L,
                            (long) round * 75 / Math.max(1, Math.min(requestedStations, candidateCount))));
                }
                continue;
            }

            heap.remove();
            int position = positions[candidate];
            int row = position / cols;
            int col = position % cols;
            Station station = new Station(row, col, elevation.getValue(row, col),
                    antennaHeight, radius);
            computeWindow(station, elevation, reach, radiusInCells,
                    windowWidth, scratch, cancellation);
            int marginalGain = (int) countUncoveredCells(scratch, windowWidth, cols,
                    rowBounds(row, reach, rows), colBounds(col, reach, cols), covered);
            gains[candidate] = marginalGain;
            evaluatedRound[candidate] = round;
            heap.add(candidate);
        }

        double coveredPercent = coveredCells * 100.0 / validCount;
        boolean targetReached = coveredCells >= coverageGoal;
        return new OptimizedPlan(List.copyOf(selected), covered, coveredPercent, targetReached, true);
    }

    private static int coverageReach(double radiusInCells, int rows, int cols) {
        return radiusInCells > 0 ? (int) Math.min((long) radiusInCells, Math.max(rows, cols)) : 0;
    }

    private static int countCandidateIndexes(Layer elevation, int stride, Set<Integer> occupied,
            CancellationCheck cancellation, IntConsumer progress) {
        int rows = elevation.getNRows();
        int cols = elevation.getNCols();
        int count = 0;
        for (long rowIndex = 0; rowIndex < rows; rowIndex += stride) {
            int row = (int) rowIndex;
            checkCancelled(cancellation);
            for (long colIndex = 0; colIndex < cols; colIndex += stride) {
                int col = (int) colIndex;
                if (isCandidate(elevation, row, col)
                        && (occupied.isEmpty() || !occupied.contains(row * cols + col))) {
                    count++;
                }
            }
            if (progress != null && row % 100 == 0) {
                progress.accept(5 + (int) ((long) row * 5 / rows));
            }
        }
        return count;
    }

    private static void fillCandidateIndexes(Layer elevation, int stride, Set<Integer> occupied, int[] positions,
            CancellationCheck cancellation, IntConsumer progress) {
        int rows = elevation.getNRows();
        int cols = elevation.getNCols();
        int index = 0;
        for (long rowIndex = 0; rowIndex < rows; rowIndex += stride) {
            int row = (int) rowIndex;
            checkCancelled(cancellation);
            for (long colIndex = 0; colIndex < cols; colIndex += stride) {
                int col = (int) colIndex;
                if (isCandidate(elevation, row, col)
                        && (occupied.isEmpty() || !occupied.contains(row * cols + col))) {
                    positions[index++] = row * cols + col;
                }
            }
            if (progress != null && row % 100 == 0) {
                progress.accept(10 + (int) ((long) row * 5 / rows));
            }
        }
    }

    private static boolean isCandidate(Layer elevation, int row, int col) {
        int rows = elevation.getNRows();
        int cols = elevation.getNCols();
        double noData = elevation.getNoData();
        double height = elevation.getValue(row, col);
        if (!(height > 0) || height == noData || Double.isNaN(height)) {
            return false;
        }
        if (col > 0 && isHigher(elevation.getValue(row, col - 1), height, noData)
                || col + 1 < cols && isHigher(elevation.getValue(row, col + 1), height, noData)) {
            return false;
        }
        int firstCol = Math.max(0, col - 1);
        int lastCol = Math.min(cols - 1, col + 1);
        return (row == 0 || !hasHigherCell(elevation, row - 1, firstCol, lastCol, height, noData))
                && (row + 1 == rows
                        || !hasHigherCell(elevation, row + 1, firstCol, lastCol, height, noData));
    }

    private static void computeWindow(Station station, Layer elevation, int reach,
            double radiusInCells, int windowWidth, BitSet coverage, CancellationCheck cancellation) {
        coverage.clear();
        int rows = elevation.getNRows();
        int cols = elevation.getNCols();
        int stationRow = station.getRow();
        int stationCol = station.getCol();
        if (stationRow < 0 || stationRow >= rows || stationCol < 0 || stationCol >= cols
                || !isValidElevation(elevation.getValue(stationRow, stationCol), elevation.getNoData())) {
            return;
        }
        int firstRow = Math.max(0, stationRow - reach);
        int lastRow = stationRow + Math.min(reach, rows - 1 - stationRow);
        int firstCol = Math.max(0, stationCol - reach);
        int lastCol = stationCol + Math.min(reach, cols - 1 - stationCol);
        double radiusSquared = radiusInCells * radiusInCells;
        double antennaElevation = station.getAntennaElevation();
        double noData = elevation.getNoData();
        for (int row = firstRow; row <= lastRow; row++) {
            checkCancelled(cancellation);
            double rowOffset = row - stationRow;
            double rowDistanceSquared = rowOffset * rowOffset;
            int localRow = row - firstRow;
            for (int col = firstCol; col <= lastCol; col++) {
                double colOffset = col - stationCol;
                if (rowDistanceSquared + colOffset * colOffset > radiusSquared) {
                    continue;
                }
                double targetElevation = elevation.getValue(row, col);
                if (isValidElevation(targetElevation, noData)
                        && hasLineOfSight(elevation, noData, stationRow, stationCol,
                                antennaElevation, row, col, targetElevation)) {
                    coverage.set(localRow * windowWidth + col - firstCol);
                }
            }
        }
    }

    private static long countDiskCells(double radiusInCells, int reach, int maximumHalfWidth) {
        long count = 0;
        double radiusSquared = radiusInCells * radiusInCells;
        for (int rowOffset = 0; rowOffset <= reach; rowOffset++) {
            int halfWidth = radiusHalfWidth(rowOffset, radiusSquared, maximumHalfWidth);
            if (halfWidth < 0) {
                continue;
            }
            long rowCells = 2L * halfWidth + 1;
            count += rowOffset == 0 ? rowCells : 2 * rowCells;
        }
        return count;
    }

    private static long candidateCoverageUpperBound(int row, int col, int rows, int cols,
            int reach, double radiusInCells, long diskCellCount) {
        if (reach <= row && row + (long) reach < rows
                && reach <= col && col + (long) reach < cols) {
            return diskCellCount;
        }
        double radiusSquared = radiusInCells * radiusInCells;
        int firstRow = Math.max(0, row - reach);
        int lastRow = row + Math.min(reach, rows - 1 - row);
        long count = 0;
        for (int targetRow = firstRow; targetRow <= lastRow; targetRow++) {
            int rowOffset = Math.abs(targetRow - row);
            int halfWidth = radiusHalfWidth(rowOffset, radiusSquared, cols);
            if (halfWidth < 0) {
                continue;
            }
            int firstCol = (int) Math.max(0L, (long) col - halfWidth);
            int lastCol = (int) Math.min(cols - 1L, (long) col + halfWidth);
            count += lastCol - firstCol + 1L;
        }
        return count;
    }

    private static int radiusHalfWidth(int rowOffset, double radiusSquared, int maximumHalfWidth) {
        double remainingSquared = radiusSquared - (double) rowOffset * rowOffset;
        if (remainingSquared < 0) {
            return -1;
        }
        return (int) Math.min(maximumHalfWidth, Math.floor(Math.sqrt(remainingSquared)));
    }

    private static long countUncoveredCells(BitSet localCoverage, int windowWidth, int rasterWidth,
            int firstRow, int firstCol, BitSet covered) {
        long count = 0;
        for (int localIndex = localCoverage.nextSetBit(0); localIndex >= 0;
                localIndex = localCoverage.nextSetBit(localIndex + 1)) {
            int row = firstRow + localIndex / windowWidth;
            int col = firstCol + localIndex % windowWidth;
            if (!covered.get(row * rasterWidth + col)) {
                count++;
            }
        }
        return count;
    }

    private static long addUncoveredCells(BitSet localCoverage, int windowWidth, int rasterWidth,
            int firstRow, int firstCol, BitSet covered) {
        long count = 0;
        for (int localIndex = localCoverage.nextSetBit(0); localIndex >= 0;
                localIndex = localCoverage.nextSetBit(localIndex + 1)) {
            int row = firstRow + localIndex / windowWidth;
            int col = firstCol + localIndex % windowWidth;
            int globalIndex = row * rasterWidth + col;
            if (!covered.get(globalIndex)) {
                covered.set(globalIndex);
                count++;
            }
        }
        return count;
    }

    private static int rowBounds(int row, int reach, int rows) {
        return Math.max(0, row - reach);
    }

    private static int colBounds(int col, int reach, int cols) {
        return Math.max(0, col - reach);
    }

    private static long countValidCells(Layer elevation, CancellationCheck cancellation) {
        long count = 0;
        double noData = elevation.getNoData();
        for (int row = 0; row < elevation.getNRows(); row++) {
            checkCancelled(cancellation);
            for (int col = 0; col < elevation.getNCols(); col++) {
                if (isValidElevation(elevation.getValue(row, col), noData)) {
                    count++;
                }
            }
        }
        return count;
    }

    private static void checkCancelled(CancellationCheck cancellation) {
        if (Thread.currentThread().isInterrupted()) {
            throw new java.util.concurrent.CancellationException("SpotFind planning was cancelled");
        }
        if (cancellation != null) {
            cancellation.check();
        }
    }

    private static final class CandidateHeap {
        private final int[] heap;
        private final int[] positions;
        private final int[] gains;
        private final int cols;
        private int size;

        CandidateHeap(int[] positions, int[] gains, int cols) {
            heap = new int[positions.length];
            this.positions = positions;
            this.gains = gains;
            this.cols = cols;
        }

        boolean isEmpty() {
            return size == 0;
        }

        int peek() {
            return heap[0];
        }

        void add(int candidate) {
            int index = size++;
            while (index > 0) {
                int parent = (index - 1) / 2;
                if (!comesBefore(candidate, heap[parent])) {
                    break;
                }
                heap[index] = heap[parent];
                index = parent;
            }
            heap[index] = candidate;
        }

        int remove() {
            int top = heap[0];
            int replacement = heap[--size];
            if (size > 0) {
                int index = 0;
                while (true) {
                    int left = index * 2 + 1;
                    if (left >= size) {
                        break;
                    }
                    int right = left + 1;
                    int child = right < size && comesBefore(heap[right], heap[left]) ? right : left;
                    if (!comesBefore(heap[child], replacement)) {
                        break;
                    }
                    heap[index] = heap[child];
                    index = child;
                }
                heap[index] = replacement;
            }
            return top;
        }

        private boolean comesBefore(int first, int second) {
            if (gains[first] != gains[second]) {
                return gains[first] > gains[second];
            }
            return positions[first] / cols < positions[second] / cols
                    || positions[first] / cols == positions[second] / cols
                    && positions[first] % cols < positions[second] % cols;
        }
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
