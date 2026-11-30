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
}
