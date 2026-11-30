package kth.gis5g.generator;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;

import kth.gis5g.generator.CityParams.HeightMode;
import kth.gis5g.generator.CityParams.SeedStyle;

public final class CityGenerator {
    private static final long HEIGHT_SEED_SALT = 0xD1B54A32D192ED03L;
    private static final int RANDOM_SEED_ATTEMPTS = 1000;

    private CityGenerator() {
    }

    public static Raster generate(CityParams params, ProgressListener progressListener) {
        if (params == null) {
            throw new IllegalArgumentException("City parameters must not be null");
        }
        if (progressListener == null) {
            throw new IllegalArgumentException("Progress listener must not be null");
        }

        int nCols = cellCount(params.widthMetres(), params.cellSize(), "widthMetres");
        int nRows = cellCount(params.heightMetres(), params.cellSize(), "heightMetres");
        long totalCells = (long) nRows * nCols;
        if (totalCells > Integer.MAX_VALUE) {
            throw new IllegalArgumentException("Raster has too many cells");
        }
        if (params.numBlocks() > totalCells) {
            throw new IllegalArgumentException("numBlocks cannot exceed the number of raster cells");
        }

        Random seedRandom = new Random(params.seed());
        List<Point> points = generateSeeds(params, seedRandom);
        if (params.seedStyle() == SeedStyle.RELAXED) {
            relaxSeeds(params, points);
        }

        List<Seed> seeds = assignHeights(params, points,
                new Random(params.seed() ^ HEIGHT_SEED_SALT));
        Raster raster = new Raster(nRows, nCols, params.widthMetres(),
                params.heightMetres(), params.cellSize());
        render(params, seeds, raster, progressListener);
        return raster;
    }

    private static int cellCount(double length, double cellSize, String name) {
        double count = Math.ceil(length / cellSize);
        if (!Double.isFinite(count) || count < 1 || count > Integer.MAX_VALUE) {
            throw new IllegalArgumentException(name + " and cellSize produce unsupported raster dimensions");
        }
        return (int) count;
    }

    private static List<Point> generateSeeds(CityParams params, Random random) {
        switch (params.seedStyle()) {
            case RANDOM:
                return randomSeeds(params, random);
            case JITTERED_GRID:
            case RELAXED:
                return jitteredGridSeeds(params, random);
            default:
                throw new IllegalArgumentException("Unsupported seedStyle: " + params.seedStyle());
        }
    }

    private static List<Point> randomSeeds(CityParams params, Random random) {
        List<Point> points = new ArrayList<>(params.numBlocks());
        double areaPerBlock = params.widthMetres() * params.heightMetres() / params.numBlocks();
        double minimumDistance = Math.sqrt(areaPerBlock) * 0.5;

        for (int i = 0; i < params.numBlocks(); i++) {
            Point accepted = null;
            for (int attempt = 0; attempt < RANDOM_SEED_ATTEMPTS; attempt++) {
                Point candidate = new Point(
                        random.nextDouble() * params.widthMetres(),
                        random.nextDouble() * params.heightMetres());
                if (isSeparated(candidate, points, minimumDistance)) {
                    accepted = candidate;
                    break;
                }
            }
            if (accepted == null) {
                throw new IllegalArgumentException(
                        "Could not place all random seeds with the minimum-distance rule; reduce numBlocks");
            }
            points.add(accepted);
        }
        return points;
    }

    private static boolean isSeparated(Point candidate, List<Point> points, double minimumDistance) {
        double minimumDistanceSquared = minimumDistance * minimumDistance;
        for (Point point : points) {
            if (distanceSquared(candidate.x, candidate.y, point.x, point.y) < minimumDistanceSquared) {
                return false;
            }
        }
        return true;
    }

    private static List<Point> jitteredGridSeeds(CityParams params, Random random) {
        int side = (int) Math.ceil(Math.sqrt(params.numBlocks()));
        double gridWidth = params.widthMetres() / side;
        double gridHeight = params.heightMetres() / side;
        List<Point> points = new ArrayList<>(params.numBlocks());

        for (int i = 0; i < params.numBlocks(); i++) {
            int row = i / side;
            int col = i % side;
            double x = (col + 0.5) * gridWidth
                    + randomOffset(random, params.jitter() * gridWidth);
            double y = (row + 0.5) * gridHeight
                    + randomOffset(random, params.jitter() * gridHeight);
            points.add(new Point(x, y));
        }
        return points;
    }

    private static double randomOffset(Random random, double maximumOffset) {
        return (random.nextDouble() * 2 - 1) * maximumOffset;
    }

    private static void relaxSeeds(CityParams params, List<Point> points) {
        if (params.lloydIterations() == 0) {
            return;
        }
        List<Point> samples = coarseSamples(params);
        for (int iteration = 0; iteration < params.lloydIterations(); iteration++) {
            double[] xSums = new double[points.size()];
            double[] ySums = new double[points.size()];
            int[] counts = new int[points.size()];

            for (Point sample : samples) {
                int nearest = nearestPoint(sample.x, sample.y, points);
                xSums[nearest] += sample.x;
                ySums[nearest] += sample.y;
                counts[nearest]++;
            }

            Point[] relaxed = new Point[points.size()];
            for (int i = 0; i < points.size(); i++) {
                relaxed[i] = counts[i] == 0
                        ? points.get(i)
                        : new Point(xSums[i] / counts[i], ySums[i] / counts[i]);
            }
            for (int i = 0; i < points.size(); i++) {
                points.set(i, relaxed[i]);
            }
        }
    }

    private static List<Point> coarseSamples(CityParams params) {
        double targetCount = Math.max(10_000.0, params.numBlocks() * 4.0);
        double spacing = Math.min(params.cellSize(),
                Math.sqrt(params.widthMetres() * params.heightMetres() / targetCount));
        int columns = cellCount(params.widthMetres(), spacing, "coarse sample width");
        int rows = cellCount(params.heightMetres(), spacing, "coarse sample height");
        if ((long) rows * columns > 1_000_000) {
            double scale = Math.sqrt((double) rows * columns / 1_000_000);
            columns = Math.max(1, (int) Math.ceil(columns / scale));
            rows = Math.max(1, (int) Math.ceil(rows / scale));
        }

        List<Point> samples = new ArrayList<>(rows * columns);
        double sampleWidth = params.widthMetres() / columns;
        double sampleHeight = params.heightMetres() / rows;
        for (int row = 0; row < rows; row++) {
            for (int col = 0; col < columns; col++) {
                samples.add(new Point((col + 0.5) * sampleWidth, (row + 0.5) * sampleHeight));
            }
        }
        return samples;
    }

    private static List<Seed> assignHeights(CityParams params, List<Point> points, Random random) {
        List<Seed> seeds = new ArrayList<>(points.size());
        double maximumQuantizedHeight = Math.min(params.maxHeight(),
                Math.floor(Math.nextUp(params.maxHeight() / params.floorHeight()))
                        * params.floorHeight());
        double centerX = params.widthMetres() / 2;
        double centerY = params.heightMetres() / 2;
        double radius = Math.max(params.cellSize(), Math.min(params.widthMetres(),
                params.heightMetres()) / 2);

        for (Point point : points) {
            boolean empty = random.nextDouble() < params.emptyFraction();
            double height = empty ? 0 : drawHeight(params, point, random,
                    maximumQuantizedHeight, centerX, centerY, radius);
            seeds.add(new Seed(point.x, point.y, height));
        }
        return seeds;
    }

    private static double drawHeight(CityParams params, Point point, Random random,
            double maximumQuantizedHeight, double centerX, double centerY, double radius) {
        double height;
        if (params.mode() == HeightMode.CONSTANT) {
            height = params.baseHeight();
        } else if (params.mode() == HeightMode.UNIFORM_RANDOM) {
            double minimumHeight = Math.max(params.floorHeight(),
                    Math.min(params.baseHeight(), maximumQuantizedHeight));
            height = minimumHeight
                    + random.nextDouble() * (maximumQuantizedHeight - minimumHeight);
        } else {
            double distance = Math.sqrt(distanceSquared(point.x, point.y, centerX, centerY));
            double scaledDistance = distance / radius;
            height = params.baseHeight()
                    + params.centerBoost() * Math.exp(-(scaledDistance * scaledDistance))
                    + params.noiseSigma() * random.nextGaussian();
        }

        if (Double.isNaN(height)) {
            height = params.baseHeight();
        }
        double boundedHeight = Math.max(params.floorHeight(),
                Math.min(maximumQuantizedHeight, height));
        double floors = Math.floor(boundedHeight / params.floorHeight() + 0.5);
        return Math.max(params.floorHeight(),
                Math.min(maximumQuantizedHeight, floors * params.floorHeight()));
    }

    private static void render(CityParams params, List<Seed> seeds, Raster raster,
            ProgressListener progressListener) {
        double halfStreetWidth = params.streetWidth() / 2;
        AtomicInteger completedRows = new AtomicInteger();
        Object progressLock = new Object();

        IntStream.range(0, raster.nRows).parallel().forEach(row -> {
            double y = params.heightMetres() - cellCenter(row, params.heightMetres(), params.cellSize());
            for (int col = 0; col < raster.nCols; col++) {
                double x = cellCenter(col, params.widthMetres(), params.cellSize());
                int owner = nearestSeed(x, y, seeds);
                boolean street = params.borderStreet()
                        && distanceToMapEdge(x, y, params.widthMetres(), params.heightMetres())
                                < halfStreetWidth;
                if (!street && halfStreetWidth > 0) {
                    street = withinStreetBand(x, y, owner, seeds, halfStreetWidth);
                }
                raster.values[row][col] = street ? 0 : seeds.get(owner).height;
            }
            synchronized (progressLock) {
                progressListener.onProgress(completedRows.incrementAndGet(), raster.nRows);
            }
        });
    }

    private static double cellCenter(int index, double extent, double cellSize) {
        double start = index * cellSize;
        double width = Math.min(cellSize, extent - start);
        return start + width / 2;
    }

    private static double distanceToMapEdge(double x, double y, double width, double height) {
        return Math.min(Math.min(x, width - x), Math.min(y, height - y));
    }

    private static boolean withinStreetBand(double x, double y, int owner,
            List<Seed> seeds, double halfStreetWidth) {
        Seed nearest = seeds.get(owner);
        double distanceToBoundary = Double.POSITIVE_INFINITY;
        for (int i = 0; i < seeds.size(); i++) {
            if (i == owner) {
                continue;
            }
            Seed other = seeds.get(i);
            double seedDistance = Math.sqrt(distanceSquared(
                    nearest.x, nearest.y, other.x, other.y));
            if (seedDistance == 0) {
                continue;
            }
            double distanceToOtherSquared = distanceSquared(x, y, other.x, other.y);
            double distanceToNearestSquared = distanceSquared(x, y, nearest.x, nearest.y);
            double edgeDistance = (distanceToOtherSquared - distanceToNearestSquared)
                    / (2 * seedDistance);
            distanceToBoundary = Math.min(distanceToBoundary, edgeDistance);
        }
        return distanceToBoundary < halfStreetWidth;
    }

    private static int nearestPoint(double x, double y, List<Point> points) {
        int nearest = 0;
        double nearestDistance = Double.POSITIVE_INFINITY;
        for (int i = 0; i < points.size(); i++) {
            Point point = points.get(i);
            double distance = distanceSquared(x, y, point.x, point.y);
            if (distance < nearestDistance) {
                nearest = i;
                nearestDistance = distance;
            }
        }
        return nearest;
    }

    private static int nearestSeed(double x, double y, List<Seed> seeds) {
        int nearest = 0;
        double nearestDistance = Double.POSITIVE_INFINITY;
        for (int i = 0; i < seeds.size(); i++) {
            Seed seed = seeds.get(i);
            double distance = distanceSquared(x, y, seed.x, seed.y);
            if (distance < nearestDistance) {
                nearest = i;
                nearestDistance = distance;
            }
        }
        return nearest;
    }

    private static double distanceSquared(double x1, double y1, double x2, double y2) {
        double dx = x1 - x2;
        double dy = y1 - y2;
        return dx * dx + dy * dy;
    }

    private record Point(double x, double y) {
    }

    private record Seed(double x, double y, double height) {
    }
}
