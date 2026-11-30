package kth.gis5g.generator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

class CityGeneratorTest {

    @Test
    void placesTwoJitteredSeedsAndDrawsTheExpectedVerticalStreetBand() {
        CityParams params = params(20, 10, 1, 2, 4, 17,
                CityParams.SeedStyle.JITTERED_GRID, 0, 0, 0, false,
                CityParams.HeightMode.CONSTANT, 9, 0, 0, 3, 30);

        Raster raster = CityGenerator.generate(params, (done, total) -> { });

        for (int row = 0; row < raster.nRows; row++) {
            for (int col = 0; col < raster.nCols; col++) {
                if (col >= 8 && col <= 11) {
                    assertEquals(0, raster.values[row][col]);
                } else {
                    assertEquals(9, raster.values[row][col]);
                }
            }
        }
    }

    @Test
    void sameSeedIsDeterministicAndDifferentSeedsChangeTheCity() {
        CityParams firstParams = params(60, 40, 2, 6, 0, 123,
                CityParams.SeedStyle.RANDOM, 0.2, 0, 0, false,
                CityParams.HeightMode.UNIFORM_RANDOM, 6, 0, 0, 3, 30);
        CityParams differentParams = params(60, 40, 2, 6, 0, 456,
                CityParams.SeedStyle.RANDOM, 0.2, 0, 0, false,
                CityParams.HeightMode.UNIFORM_RANDOM, 6, 0, 0, 3, 30);

        Raster first = CityGenerator.generate(firstParams, (done, total) -> { });
        Raster repeated = CityGenerator.generate(firstParams, (done, total) -> { });
        Raster different = CityGenerator.generate(differentParams, (done, total) -> { });

        assertRastersEqual(first, repeated);
        assertRastersDifferent(first, different);
    }

    @Test
    void buildingsHaveAtLeastOneQuantizedFloor() {
        CityParams params = params(20, 10, 1, 4, 0, 8,
                CityParams.SeedStyle.JITTERED_GRID, 0, 0, 0, false,
                CityParams.HeightMode.CONSTANT, 0, 0, 0, 3, 6);

        Raster raster = CityGenerator.generate(params, (done, total) -> { });

        for (double[] row : raster.values) {
            for (double height : row) {
                assertTrue(height >= 3);
                assertEquals(0, height % 3);
            }
        }
    }

    @Test
    void emptyFractionOneLeavesEveryBlockOpenGround() {
        CityParams params = params(20, 10, 1, 4, 0, 8,
                CityParams.SeedStyle.JITTERED_GRID, 0, 0, 1, false,
                CityParams.HeightMode.CONSTANT, 9, 0, 0, 3, 30);

        Raster raster = CityGenerator.generate(params, (done, total) -> { });

        for (double[] row : raster.values) {
            for (double height : row) {
                assertEquals(0, height);
            }
        }
    }

    @Test
    void streetWidthChangesOnlyWhichCellsAreStreets() {
        CityParams narrow = params(30, 20, 1, 4, 0, 19,
                CityParams.SeedStyle.JITTERED_GRID, 0.2, 0, 0, false,
                CityParams.HeightMode.UNIFORM_RANDOM, 6, 0, 0, 3, 30);
        CityParams wide = params(30, 20, 1, 4, 8, 19,
                CityParams.SeedStyle.JITTERED_GRID, 0.2, 0, 0, false,
                CityParams.HeightMode.UNIFORM_RANDOM, 6, 0, 0, 3, 30);

        Raster narrowRaster = CityGenerator.generate(narrow, (done, total) -> { });
        Raster wideRaster = CityGenerator.generate(wide, (done, total) -> { });
        int remainingBuildings = 0;

        for (int row = 0; row < wideRaster.nRows; row++) {
            for (int col = 0; col < wideRaster.nCols; col++) {
                if (wideRaster.values[row][col] > 0) {
                    remainingBuildings++;
                    assertEquals(narrowRaster.values[row][col], wideRaster.values[row][col]);
                }
            }
        }
        assertTrue(remainingBuildings > 0);
    }

    @Test
    void cityCenterFalloffRaisesCentralHeightsOnAverage() {
        CityParams params = params(100, 100, 2, 100, 0, 29,
                CityParams.SeedStyle.JITTERED_GRID, 0, 0, 0, false,
                CityParams.HeightMode.CITY_CENTER_FALLOFF, 6, 24, 0, 3, 60);

        Raster raster = CityGenerator.generate(params, (done, total) -> { });

        assertTrue(averageCentralHeight(raster) > averageEdgeHeight(raster));
    }

    @Test
    void relaxedStyleReportsMonotonicRowProgress() {
        CityParams params = params(30, 20, 1, 8, 2, 31,
                CityParams.SeedStyle.RELAXED, 0.25, 2, 0.1, true,
                CityParams.HeightMode.CONSTANT, 9, 0, 0, 3, 30);
        List<Integer> completedRows = new ArrayList<>();

        Raster raster = CityGenerator.generate(params,
                (completed, total) -> {
                    assertEquals(rasterRows(20, 1), total);
                    completedRows.add(completed);
                });

        assertEquals(20, raster.nRows);
        assertEquals(20, completedRows.size());
        for (int row = 0; row < completedRows.size(); row++) {
            assertEquals(row + 1, completedRows.get(row));
        }
        for (int col = 0; col < raster.nCols; col++) {
            assertEquals(0, raster.values[0][col]);
            assertEquals(0, raster.values[raster.nRows - 1][col]);
        }
    }

    @Test
    void validatesInvalidParametersWithFieldNames() {
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> params(10, 10, 1, 1, 1, 0,
                        CityParams.SeedStyle.RANDOM, 0, 0, 1.1, false,
                        CityParams.HeightMode.CONSTANT, 3, 0, 0, 3, 6));

        assertTrue(error.getMessage().contains("emptyFraction"));
        assertThrows(IllegalArgumentException.class,
                () -> CityGenerator.generate(null, (done, total) -> { }));
    }

    private CityParams params(double width, double height, double cellSize,
            int numBlocks, double streetWidth, long seed,
            CityParams.SeedStyle seedStyle, double jitter, int lloydIterations,
            double emptyFraction, boolean borderStreet, CityParams.HeightMode mode,
            double baseHeight, double centerBoost, double noiseSigma,
            double floorHeight, double maxHeight) {
        return new CityParams(width, height, cellSize, numBlocks, streetWidth, seed,
                seedStyle, jitter, lloydIterations, emptyFraction, borderStreet,
                mode, baseHeight, centerBoost, noiseSigma, floorHeight, maxHeight);
    }

    private int rasterRows(double height, double cellSize) {
        return (int) Math.ceil(height / cellSize);
    }

    private void assertRastersEqual(Raster first, Raster second) {
        assertEquals(first.nRows, second.nRows);
        assertEquals(first.nCols, second.nCols);
        for (int row = 0; row < first.nRows; row++) {
            for (int col = 0; col < first.nCols; col++) {
                assertEquals(first.values[row][col], second.values[row][col]);
            }
        }
    }

    private void assertRastersDifferent(Raster first, Raster second) {
        boolean foundDifference = false;
        for (int row = 0; row < first.nRows; row++) {
            for (int col = 0; col < first.nCols; col++) {
                if (first.values[row][col] != second.values[row][col]) {
                    foundDifference = true;
                    break;
                }
            }
            if (foundDifference) {
                break;
            }
        }
        assertTrue(foundDifference);
    }

    private double averageCentralHeight(Raster raster) {
        double sum = 0;
        int count = 0;
        for (int row = 0; row < raster.nRows; row++) {
            for (int col = 0; col < raster.nCols; col++) {
                double x = (col + 0.5) * raster.resolution;
                double y = raster.heightMetres - (row + 0.5) * raster.resolution;
                if (x >= 40 && x <= 60 && y >= 40 && y <= 60) {
                    sum += raster.values[row][col];
                    count++;
                }
            }
        }
        return sum / count;
    }

    private double averageEdgeHeight(Raster raster) {
        double sum = 0;
        int count = 0;
        for (int row = 0; row < raster.nRows; row++) {
            for (int col = 0; col < raster.nCols; col++) {
                if (row == 0 || row == raster.nRows - 1
                        || col == 0 || col == raster.nCols - 1) {
                    sum += raster.values[row][col];
                    count++;
                }
            }
        }
        return sum / count;
    }
}
