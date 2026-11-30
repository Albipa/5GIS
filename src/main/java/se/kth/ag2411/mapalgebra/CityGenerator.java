package se.kth.ag2411.mapalgebra;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

public final class CityGenerator {

    private static final double DEFAULT_FLOOR_HEIGHT = 3.0;

    private CityGenerator() {
    }

    /**
     * Generates one city raster from an extent mask. Valid cells start at street level (0);
     * each generated building is a contiguous cluster with one quantized roof height.
     */
    public static Layer generate(Layer extent, int buildingCount, int maxFootprintCells,
            int maxFloors, long seed) {
        return generate(extent, buildingCount, maxFootprintCells, maxFloors, DEFAULT_FLOOR_HEIGHT, seed);
    }

    public static Layer generate(Layer extent, int buildingCount, int maxFootprintCells,
            int maxFloors, double floorHeight, long seed) {
        validateInputs(extent, buildingCount, maxFootprintCells, maxFloors, floorHeight);

        int cellCount = extent.nRows * extent.nCols;
        Layer city = Layer.blankLike(extent, "city");
        List<Integer> availableCells = new ArrayList<>();
        int[] availablePositions = new int[cellCount];
        Arrays.fill(availablePositions, -1);

        for (int row = 0; row < extent.nRows; row++) {
            if (extent.values[row] == null || extent.values[row].length != extent.nCols) {
                throw new IllegalArgumentException("Extent raster has invalid row " + row);
            }
            for (int col = 0; col < extent.nCols; col++) {
                double value = extent.values[row][col];
                if (isNoData(value, extent.nullValue)) {
                    continue;
                }
                if (!Double.isFinite(value)) {
                    throw new IllegalArgumentException("Extent raster has a non-finite value at row "
                            + row + ", column " + col);
                }
                city.values[row][col] = 0;
                addAvailableCell(row * extent.nCols + col, availableCells, availablePositions);
            }
        }

        if (buildingCount > availableCells.size()) {
            throw new IllegalArgumentException("Building count cannot exceed the number of valid extent cells");
        }

        Random random = new Random(seed);
        boolean[] queued = new boolean[cellCount];
        List<Integer> frontier = new ArrayList<>();

        for (int building = 0; building < buildingCount; building++) {
            int seedIndex = random.nextInt(availableCells.size());
            int seedCell = availableCells.get(seedIndex);
            removeAvailableCell(seedCell, availableCells, availablePositions);

            int remainingBuildings = buildingCount - building - 1;
            int sizeLimit = (int) Math.min(maxFootprintCells,
                    (long) availableCells.size() + 1 - remainingBuildings);
            int targetSize = 1 + random.nextInt(sizeLimit);
            double height = floorHeight * (1 + random.nextInt(maxFloors));

            city.values[seedCell / extent.nCols][seedCell % extent.nCols] = height;
            int footprintSize = 1;
            frontier.clear();
            addNeighbors(seedCell, extent.nRows, extent.nCols, availablePositions, queued, frontier);

            while (footprintSize < targetSize && !frontier.isEmpty()) {
                int frontierIndex = random.nextInt(frontier.size());
                int cell = frontier.remove(frontierIndex);
                queued[cell] = false;
                if (availablePositions[cell] < 0) {
                    continue;
                }

                removeAvailableCell(cell, availableCells, availablePositions);
                city.values[cell / extent.nCols][cell % extent.nCols] = height;
                footprintSize++;
                addNeighbors(cell, extent.nRows, extent.nCols, availablePositions, queued, frontier);
            }

            for (int cell : frontier) {
                queued[cell] = false;
            }
        }

        return city;
    }

    private static void validateInputs(Layer extent, int buildingCount, int maxFootprintCells,
            int maxFloors, double floorHeight) {
        if (extent == null) {
            throw new IllegalArgumentException("Extent raster must not be null");
        }
        if (extent.nRows <= 0 || extent.nCols <= 0
                || extent.nRows > Integer.MAX_VALUE / extent.nCols) {
            throw new IllegalArgumentException("Extent raster dimensions must be positive and supported");
        }
        if (extent.values == null || extent.values.length != extent.nRows
                || extent.origin == null || extent.origin.length < 2) {
            throw new IllegalArgumentException("Extent raster must have values and a two-dimensional origin");
        }
        if (!Double.isFinite(extent.resolution) || extent.resolution <= 0) {
            throw new IllegalArgumentException("Extent raster resolution must be finite and positive");
        }
        if (extent.nullValue == 0) {
            throw new IllegalArgumentException("Nodata must differ from street-level value 0");
        }
        if (buildingCount < 0) {
            throw new IllegalArgumentException("Building count must not be negative");
        }
        if (maxFootprintCells <= 0) {
            throw new IllegalArgumentException("Maximum footprint size must be positive");
        }
        if (maxFloors <= 0) {
            throw new IllegalArgumentException("Maximum floors must be positive");
        }
        if (!Double.isFinite(floorHeight) || floorHeight <= 0
                || !Double.isFinite(floorHeight * maxFloors)) {
            throw new IllegalArgumentException("Floor height and maximum building height must be finite and positive");
        }
        double nodataFloors = Math.rint(extent.nullValue / floorHeight);
        if (extent.nullValue > 0 && nodataFloors >= 1 && nodataFloors <= maxFloors
                && floorHeight * nodataFloors == extent.nullValue) {
            throw new IllegalArgumentException("Nodata value conflicts with a possible building height");
        }
    }

    private static void addAvailableCell(int cell, List<Integer> availableCells, int[] availablePositions) {
        availablePositions[cell] = availableCells.size();
        availableCells.add(cell);
    }

    private static void removeAvailableCell(int cell, List<Integer> availableCells, int[] availablePositions) {
        int index = availablePositions[cell];
        int lastIndex = availableCells.size() - 1;
        int lastCell = availableCells.get(lastIndex);
        availableCells.set(index, lastCell);
        availablePositions[lastCell] = index;
        availableCells.remove(lastIndex);
        availablePositions[cell] = -1;
    }

    private static void addNeighbors(int cell, int nRows, int nCols, int[] availablePositions,
            boolean[] queued, List<Integer> frontier) {
        int row = cell / nCols;
        int col = cell % nCols;
        if (row > 0) {
            addToFrontier(cell - nCols, availablePositions, queued, frontier);
        }
        if (row + 1 < nRows) {
            addToFrontier(cell + nCols, availablePositions, queued, frontier);
        }
        if (col > 0) {
            addToFrontier(cell - 1, availablePositions, queued, frontier);
        }
        if (col + 1 < nCols) {
            addToFrontier(cell + 1, availablePositions, queued, frontier);
        }
    }

    private static void addToFrontier(int cell, int[] availablePositions, boolean[] queued,
            List<Integer> frontier) {
        if (availablePositions[cell] >= 0 && !queued[cell]) {
            queued[cell] = true;
            frontier.add(cell);
        }
    }

    private static boolean isNoData(double value, double noDataValue) {
        return Double.isNaN(value) || value == noDataValue;
    }
}
