package kth.gis5g.generator;

import se.kth.ag2411.mapalgebra.Layer;

public final class Raster extends Layer {
    public final double widthMetres;
    public final double heightMetres;

    Raster(int nRows, int nCols, double widthMetres, double heightMetres, double cellSize) {
        super("city", nRows, nCols, new double[]{0, 0}, cellSize, -9999);
        this.widthMetres = widthMetres;
        this.heightMetres = heightMetres;
    }

    private Raster(int nRows, int nCols, double widthMetres, double heightMetres,
            double cellSize, double[] origin, double nullValue, double[][] values) {
        super("city", nRows, nCols, origin, cellSize, nullValue, values);
        this.widthMetres = widthMetres;
        this.heightMetres = heightMetres;
    }

    public static Raster wrapValues(int nRows, int nCols, double widthMetres, double heightMetres,
            double cellSize, double[] origin, double nullValue, double[][] values) {
        if (nRows <= 0 || nCols <= 0 || values == null || values.length != nRows
                || origin == null || origin.length < 2
                || !Double.isFinite(widthMetres) || widthMetres <= 0
                || !Double.isFinite(heightMetres) || heightMetres <= 0
                || !Double.isFinite(cellSize) || cellSize <= 0
                || !Double.isFinite(origin[0]) || !Double.isFinite(origin[1])) {
            throw new IllegalArgumentException("Raster dimensions and grid metadata must be valid");
        }
        for (int row = 0; row < nRows; row++) {
            if (values[row] == null || values[row].length != nCols) {
                throw new IllegalArgumentException("Raster has invalid row " + row);
            }
        }
        return new Raster(nRows, nCols, widthMetres, heightMetres,
                cellSize, origin, nullValue, values);
    }

    public static Raster fromLayer(Layer layer) {
        validateLayer(layer);
        return copyLayer(layer, layer.nCols * layer.resolution,
                layer.nRows * layer.resolution, layer.resolution);
    }

    public static Raster fromLayer(Layer layer, CityParams params) {
        if (params == null) {
            return fromLayer(layer);
        }
        validateLayer(layer);
        double columns = Math.ceil(params.widthMetres() / params.cellSize());
        double rows = Math.ceil(params.heightMetres() / params.cellSize());
        if (columns != layer.nCols || rows != layer.nRows) {
            throw new IllegalArgumentException("City parameters do not match the ASCII grid dimensions");
        }
        return copyLayer(layer, params.widthMetres(), params.heightMetres(), params.cellSize());
    }

    private static void validateLayer(Layer layer) {
        if (layer == null) {
            throw new IllegalArgumentException("Layer must not be null");
        }
        if (layer.nRows <= 0 || layer.nCols <= 0 || layer.values == null
                || layer.values.length != layer.nRows || layer.origin == null || layer.origin.length < 2
                || !Double.isFinite(layer.resolution) || layer.resolution <= 0
                || !Double.isFinite(layer.origin[0]) || !Double.isFinite(layer.origin[1])) {
            throw new IllegalArgumentException("Layer has invalid raster dimensions or grid metadata");
        }
    }

    private static Raster copyLayer(Layer layer, double width, double height, double cellSize) {
        if (!Double.isFinite(width) || !Double.isFinite(height) || !Double.isFinite(cellSize)
                || width <= 0 || height <= 0 || cellSize <= 0) {
            throw new IllegalArgumentException("Layer extent and cell size must be finite and positive");
        }
        Raster raster = new Raster(layer.nRows, layer.nCols, width, height, cellSize);
        raster.origin = layer.origin.clone();
        raster.nullValue = layer.nullValue;
        for (int row = 0; row < layer.nRows; row++) {
            if (layer.values[row] == null || layer.values[row].length != layer.nCols) {
                throw new IllegalArgumentException("Layer has invalid raster row " + row);
            }
            System.arraycopy(layer.values[row], 0, raster.values[row], 0, layer.nCols);
        }
        return raster;
    }
}
