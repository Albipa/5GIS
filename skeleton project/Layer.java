package signalplanner;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;

/**
 * A raster layer read from / written to an ESRI ASCII Grid (.asc) file.
 * Used for the elevation input and for the coverage map output.
 */
public class Layer {

    private String name;
    private int nRows;
    private int nCols;
    private double xll;        // x of lower-left corner
    private double yll;        // y of lower-left corner
    private double cellSize;
    private double noData;
    private double[][] values; // values[row][col], row 0 = top

    /** Opens a raster from an ASCII Grid file. */
    public Layer(String name, String path) throws IOException {
        this.name = name;
        try (BufferedReader reader = new BufferedReader(new FileReader(path))) {
            // TODO: read the 6 header lines (ncols, nrows, xllcorner, yllcorner, cellsize, NODATA_value)
            // TODO: read nRows lines of values into this.values
        }
    }

    /** Creates an empty layer with the same size and georeference as a template. */
    public Layer(String name, Layer template) {
        this.name = name;
        this.nRows = template.nRows;
        this.nCols = template.nCols;
        this.xll = template.xll;
        this.yll = template.yll;
        this.cellSize = template.cellSize;
        this.noData = template.noData;
        this.values = new double[nRows][nCols];
    }

    /** Writes this layer to an ASCII Grid file. */
    public void save(String path) throws IOException {
        try (BufferedWriter writer = new BufferedWriter(new FileWriter(path))) {
            // TODO: write header and values
        }
    }

    public double getValue(int row, int col) {
        return values[row][col];
    }

    public void setValue(int row, int col, double value) {
        values[row][col] = value;
    }

    public boolean isNoData(int row, int col) {
        return values[row][col] == noData;
    }

    /** x coordinate of the centre of a column. */
    public double getX(int col) {
        return xll + (col + 0.5) * cellSize;
    }

    /** y coordinate of the centre of a row (row 0 is the top row). */
    public double getY(int row) {
        return yll + (nRows - row - 0.5) * cellSize;
    }

    public String getName() { return name; }
    public int getNRows() { return nRows; }
    public int getNCols() { return nCols; }
    public double getCellSize() { return cellSize; }
    public double getNoData() { return noData; }
}
