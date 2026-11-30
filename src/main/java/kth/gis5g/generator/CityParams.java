package kth.gis5g.generator;

public record CityParams(
        double widthMetres,
        double heightMetres,
        double cellSize,
        int numBlocks,
        double streetWidth,
        long seed,
        SeedStyle seedStyle,
        double jitter,
        int lloydIterations,
        double emptyFraction,
        boolean borderStreet,
        HeightMode mode,
        double baseHeight,
        double centerBoost,
        double noiseSigma,
        double floorHeight,
        double maxHeight) {

    public CityParams {
        requirePositiveFinite(widthMetres, "widthMetres");
        requirePositiveFinite(heightMetres, "heightMetres");
        if (!Double.isFinite(widthMetres * heightMetres)) {
            throw new IllegalArgumentException("widthMetres * heightMetres must be finite");
        }
        requirePositiveFinite(cellSize, "cellSize");
        if (numBlocks <= 0) {
            throw new IllegalArgumentException("numBlocks must be positive");
        }
        requireNonNegativeFinite(streetWidth, "streetWidth");
        if (seedStyle == null) {
            throw new IllegalArgumentException("seedStyle must not be null");
        }
        if (!Double.isFinite(jitter) || jitter < 0 || jitter > 0.5) {
            throw new IllegalArgumentException("jitter must be between 0 and 0.5 grid-cell widths");
        }
        if (lloydIterations < 0) {
            throw new IllegalArgumentException("lloydIterations must not be negative");
        }
        if (!Double.isFinite(emptyFraction) || emptyFraction < 0 || emptyFraction > 1) {
            throw new IllegalArgumentException("emptyFraction must be between 0 and 1");
        }
        if (mode == null) {
            throw new IllegalArgumentException("mode must not be null");
        }
        requireNonNegativeFinite(baseHeight, "baseHeight");
        requireNonNegativeFinite(centerBoost, "centerBoost");
        requireNonNegativeFinite(noiseSigma, "noiseSigma");
        requirePositiveFinite(floorHeight, "floorHeight");
        requirePositiveFinite(maxHeight, "maxHeight");
        if (baseHeight > maxHeight) {
            throw new IllegalArgumentException("baseHeight must not exceed maxHeight");
        }
        if (maxHeight < floorHeight) {
            throw new IllegalArgumentException("maxHeight must be at least one floorHeight");
        }
        if (!Double.isFinite(maxHeight / floorHeight)
                || Math.floor(Math.nextUp(maxHeight / floorHeight)) < 1) {
            throw new IllegalArgumentException("maxHeight must allow at least one complete floor");
        }
    }

    private static void requirePositiveFinite(double value, String name) {
        if (!Double.isFinite(value) || value <= 0) {
            throw new IllegalArgumentException(name + " must be finite and positive");
        }
    }

    private static void requireNonNegativeFinite(double value, String name) {
        if (!Double.isFinite(value) || value < 0) {
            throw new IllegalArgumentException(name + " must be finite and non-negative");
        }
    }

    public enum SeedStyle {
        RANDOM,
        JITTERED_GRID,
        RELAXED
    }

    public enum HeightMode {
        UNIFORM_RANDOM,
        CITY_CENTER_FALLOFF,
        CONSTANT
    }
}
