package se.kth.ag2411.mapalgebra;

public final class VoronoiStreetDistance {

    private VoronoiStreetDistance() {
    }

    public static Result compute(Layer streetSites) {
        if (streetSites == null) {
            throw new IllegalArgumentException("Street-site layer must not be null");
        }

        // Legacy-derived: use Layer's metadata-preserving blank-grid helper for both outputs.
        Layer distances = Layer.blankLike(streetSites, streetSites.name + " distance");
        Layer blockIds = Layer.blankLike(streetSites, streetSites.name + " block IDs");

        // New brute-force Voronoi scan: valid cells are sites and their values are the IDs.
        for (int row = 0; row < streetSites.nRows; row++) {
            for (int col = 0; col < streetSites.nCols; col++) {
                if (isNoData(streetSites.values[row][col], streetSites.nullValue)) {
                    continue;
                }

                double nearestDistance = Double.POSITIVE_INFINITY;
                double nearestId = streetSites.nullValue;
                for (int siteRow = 0; siteRow < streetSites.nRows; siteRow++) {
                    for (int siteCol = 0; siteCol < streetSites.nCols; siteCol++) {
                        double siteId = streetSites.values[siteRow][siteCol];
                        if (isNoData(siteId, streetSites.nullValue)) {
                            continue;
                        }

                        double rowDistance = row - siteRow;
                        double colDistance = col - siteCol;
                        double distance = Math.hypot(rowDistance, colDistance);
                        if (distance < nearestDistance) {
                            nearestDistance = distance;
                            nearestId = siteId;
                        }
                    }
                }

                distances.values[row][col] = nearestDistance;
                blockIds.values[row][col] = nearestId;
            }
        }

        return new Result(distances, blockIds);
    }

    public static Result compute(Layer streetSites, String distanceLayerName, String blockIdLayerName) {
        Result result = compute(streetSites);
        result.distanceLayer.name = distanceLayerName;
        result.blockIdLayer.name = blockIdLayerName;
        return result;
    }

    private static boolean isNoData(double value, double noDataValue) {
        return Double.isNaN(value) || value == noDataValue;
    }

    public static final class Result {
        public final Layer distanceLayer;
        public final Layer blockIdLayer;

        private Result(Layer distanceLayer, Layer blockIdLayer) {
            this.distanceLayer = distanceLayer;
            this.blockIdLayer = blockIdLayer;
        }
    }
}
