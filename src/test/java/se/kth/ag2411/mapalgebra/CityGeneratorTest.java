package se.kth.ag2411.mapalgebra;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayDeque;
import java.util.Queue;

import org.junit.jupiter.api.Test;

class CityGeneratorTest {

    @Test
    void createsDeterministicContiguousBuildingsWithQuantizedHeightsAndStreetCells() {
        Layer extent = new Layer("extent", 6, 6, new double[]{10, 20}, 2, -9999);

        Layer first = CityGenerator.generate(extent, 1, 8, 4, 3, 42);
        Layer second = CityGenerator.generate(extent, 1, 8, 4, 3, 42);

        assertEquals("city", first.name);
        assertEquals(extent.origin[0], first.origin[0]);
        assertEquals(extent.resolution, first.resolution);

        int buildingCells = 0;
        int streetCells = 0;
        double buildingHeight = -1;
        for (int row = 0; row < first.nRows; row++) {
            for (int col = 0; col < first.nCols; col++) {
                assertEquals(first.values[row][col], second.values[row][col]);
                double value = first.values[row][col];
                if (value == 0) {
                    streetCells++;
                } else {
                    buildingCells++;
                    buildingHeight = value;
                    assertEquals(0, value % 3);
                    assertTrue(value >= 3 && value <= 12);
                }
            }
        }

        assertTrue(buildingCells > 0 && buildingCells <= 8);
        assertTrue(streetCells > 0);
        assertEquals(buildingCells, countConnectedCells(first, buildingHeight));
    }

    @Test
    void preservesNodataAndRejectsImpossibleBuildingCounts() {
        Layer extent = new Layer("extent", 2, 3, new double[]{0, 0}, 1, -9999);
        extent.values[0][2] = -9999;

        Layer city = CityGenerator.generate(extent, 1, 1, 2, 7);

        assertEquals(-9999, city.values[0][2]);
        int buildingCells = 0;
        int streetCells = 0;
        for (double[] row : city.values) {
            for (double value : row) {
                if (value > 0) {
                    buildingCells++;
                    assertEquals(0, value % 3);
                    assertTrue(value <= 6);
                } else if (value == 0) {
                    streetCells++;
                }
            }
        }
        assertEquals(1, buildingCells);
        assertEquals(4, streetCells);
        assertEquals(0, city.values[1][2]);
        assertThrows(IllegalArgumentException.class,
                () -> CityGenerator.generate(extent, 6, 1, 2, 3, 7));
    }

    @Test
    void rejectsNodataThatConflictsWithStreetLevel() {
        Layer extent = new Layer("extent", 1, 1, new double[]{0, 0}, 1, 0);

        assertThrows(IllegalArgumentException.class,
                () -> CityGenerator.generate(extent, 0, 1, 2, 3, 7));
    }

    private int countConnectedCells(Layer layer, double height) {
        boolean[][] visited = new boolean[layer.nRows][layer.nCols];
        Queue<Integer> queue = new ArrayDeque<>();
        int start = -1;
        int total = 0;
        for (int row = 0; row < layer.nRows; row++) {
            for (int col = 0; col < layer.nCols; col++) {
                if (layer.values[row][col] == height) {
                    total++;
                    if (start < 0) {
                        start = row * layer.nCols + col;
                    }
                }
            }
        }
        if (start < 0) {
            return 0;
        }

        queue.add(start);
        visited[start / layer.nCols][start % layer.nCols] = true;
        int connected = 0;
        while (!queue.isEmpty()) {
            int cell = queue.remove();
            int row = cell / layer.nCols;
            int col = cell % layer.nCols;
            connected++;
            addIfUnvisited(layer, height, visited, queue, row - 1, col);
            addIfUnvisited(layer, height, visited, queue, row + 1, col);
            addIfUnvisited(layer, height, visited, queue, row, col - 1);
            addIfUnvisited(layer, height, visited, queue, row, col + 1);
        }
        assertEquals(total, connected);
        return connected;
    }

    private void addIfUnvisited(Layer layer, double height, boolean[][] visited,
            Queue<Integer> queue, int row, int col) {
        if (row >= 0 && row < layer.nRows && col >= 0 && col < layer.nCols
                && !visited[row][col] && layer.values[row][col] == height) {
            visited[row][col] = true;
            queue.add(row * layer.nCols + col);
        }
    }
}
