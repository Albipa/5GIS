package se.kth.ag2411.mapalgebra;

import java.util.ArrayList;
import java.util.List;

public final class LloydRelaxation {

    private LloydRelaxation() {
    }

    public static Layer relax(Layer seedIds, Layer domainMask, int iterations) {
        validateInputs(seedIds, domainMask, iterations);
        List<Site> sites = readSites(seedIds, domainMask);
        int validCellCount = countValidCells(domainMask);
        if (sites.size() > validCellCount) {
            throw new IllegalArgumentException("The domain must contain at least one valid cell per site");
        }

        for (int iteration = 0; iteration < iterations; iteration++) {
            relaxOnce(sites, domainMask);
        }

        // Legacy-derived: Layer.blankLike preserves the domain grid and initializes
        // cells to its Nodata sentinel before the relaxed site IDs are placed.
        Layer relaxedSites = Layer.blankLike(domainMask, seedIds.name + " relaxed");
        for (Site site : sites) {
            relaxedSites.values[site.row][site.col] = site.id;
        }
        return relaxedSites;
    }

    private static void validateInputs(Layer seedIds, Layer domainMask, int iterations) {
        if (seedIds == null || domainMask == null) {
            throw new IllegalArgumentException("Seed-ID layer and domain mask must not be null");
        }
        if (iterations < 0) {
            throw new IllegalArgumentException("Iteration count must not be negative");
        }
        if (seedIds.nRows != domainMask.nRows || seedIds.nCols != domainMask.nCols) {
            throw new IllegalArgumentException("Seed-ID layer and domain mask dimensions must match");
        }
        if (seedIds.resolution != domainMask.resolution
                || seedIds.origin[0] != domainMask.origin[0]
                || seedIds.origin[1] != domainMask.origin[1]) {
            throw new IllegalArgumentException("Seed-ID layer and domain mask grids must be aligned");
        }
    }

    private static List<Site> readSites(Layer seedIds, Layer domainMask) {
        List<Site> sites = new ArrayList<>();
        for (int row = 0; row < seedIds.nRows; row++) {
            for (int col = 0; col < seedIds.nCols; col++) {
                double id = seedIds.values[row][col];
                if (isNoData(id, seedIds.nullValue)) {
                    continue;
                }
                if (isNoData(domainMask.values[row][col], domainMask.nullValue)) {
                    throw new IllegalArgumentException("A seed is located outside the valid domain at row "
                            + row + ", column " + col);
                }
                if (!Double.isFinite(id)) {
                    throw new IllegalArgumentException("Site IDs must be finite numbers");
                }
                if (id == domainMask.nullValue) {
                    throw new IllegalArgumentException("Site ID at row " + row + ", column " + col
                            + " equals the output domain's Nodata value");
                }
                sites.add(new Site(id, row, col));
            }
        }
        if (sites.isEmpty()) {
            throw new IllegalArgumentException("At least one valid seed site is required");
        }
        return sites;
    }

    private static int countValidCells(Layer domainMask) {
        int count = 0;
        for (int row = 0; row < domainMask.nRows; row++) {
            for (int col = 0; col < domainMask.nCols; col++) {
                if (!isNoData(domainMask.values[row][col], domainMask.nullValue)) {
                    count++;
                }
            }
        }
        return count;
    }

    private static void relaxOnce(List<Site> sites, Layer domainMask) {
        double[] rowSums = new double[sites.size()];
        double[] colSums = new double[sites.size()];
        int[] counts = new int[sites.size()];

        for (int row = 0; row < domainMask.nRows; row++) {
            for (int col = 0; col < domainMask.nCols; col++) {
                if (isNoData(domainMask.values[row][col], domainMask.nullValue)) {
                    continue;
                }
                int nearestSite = nearestSite(sites, row, col);
                rowSums[nearestSite] += row;
                colSums[nearestSite] += col;
                counts[nearestSite]++;
            }
        }

        boolean[][] occupied = new boolean[domainMask.nRows][domainMask.nCols];
        for (Site site : sites) {
            site.row = -1;
            site.col = -1;
        }
        for (int index = 0; index < sites.size(); index++) {
            if (counts[index] == 0) {
                throw new IllegalStateException("A site has no domain cells assigned to it");
            }
            double centroidRow = rowSums[index] / counts[index];
            double centroidCol = colSums[index] / counts[index];
            Cell destination = nearestUnoccupiedCell(domainMask, occupied, centroidRow, centroidCol);
            sites.get(index).row = destination.row;
            sites.get(index).col = destination.col;
            occupied[destination.row][destination.col] = true;
        }
    }

    private static int nearestSite(List<Site> sites, int row, int col) {
        int nearestIndex = 0;
        double nearestDistanceSquared = Double.POSITIVE_INFINITY;
        for (int index = 0; index < sites.size(); index++) {
            Site site = sites.get(index);
            double rowDistance = row - site.row;
            double colDistance = col - site.col;
            double distanceSquared = rowDistance * rowDistance + colDistance * colDistance;
            if (distanceSquared < nearestDistanceSquared) {
                nearestDistanceSquared = distanceSquared;
                nearestIndex = index;
            }
        }
        return nearestIndex;
    }

    private static Cell nearestUnoccupiedCell(Layer domainMask, boolean[][] occupied,
            double centroidRow, double centroidCol) {
        Cell nearestCell = null;
        double nearestDistanceSquared = Double.POSITIVE_INFINITY;
        for (int row = 0; row < domainMask.nRows; row++) {
            for (int col = 0; col < domainMask.nCols; col++) {
                if (occupied[row][col] || isNoData(domainMask.values[row][col], domainMask.nullValue)) {
                    continue;
                }
                double rowDistance = row - centroidRow;
                double colDistance = col - centroidCol;
                double distanceSquared = rowDistance * rowDistance + colDistance * colDistance;
                if (distanceSquared < nearestDistanceSquared) {
                    nearestDistanceSquared = distanceSquared;
                    nearestCell = new Cell(row, col);
                }
            }
        }
        if (nearestCell == null) {
            throw new IllegalStateException("Unable to place all relaxed sites in the valid domain");
        }
        return nearestCell;
    }

    private static boolean isNoData(double value, double noDataValue) {
        return Double.isNaN(value) || value == noDataValue;
    }

    private static final class Site {
        private final double id;
        private int row;
        private int col;

        private Site(double id, int row, int col) {
            this.id = id;
            this.row = row;
            this.col = col;
        }
    }

    private static final class Cell {
        private final int row;
        private final int col;

        private Cell(int row, int col) {
            this.row = row;
            this.col = col;
        }
    }
}
