package signalplanner;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.util.StringTokenizer;

import kth.gis5g.generator.Raster;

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

    private Layer() {
    }

    /** Copies the in-memory city grid and its georeference for planning. */
    Layer(Raster raster) {
        this.name = "elevation";
        this.nRows = raster.nRows;
        this.nCols = raster.nCols;
        this.xll = raster.origin[0];
        this.yll = raster.origin[1];
        this.cellSize = raster.resolution;
        this.noData = raster.nullValue;
        this.values = new double[nRows][];
        for (int row = 0; row < nRows; row++) {
            this.values[row] = raster.values[row].clone();
        }
    }

    static Layer readOnlyView(Raster raster) {
        Layer view = new Layer();
        view.name = "elevation";
        view.nRows = raster.nRows;
        view.nCols = raster.nCols;
        view.xll = raster.origin[0];
        view.yll = raster.origin[1];
        view.cellSize = raster.resolution;
        view.noData = raster.nullValue;
        view.values = raster.values;
        return view;
    }

    Raster rasterView() {
        return Raster.wrapValues(nRows, nCols, nCols * cellSize, nRows * cellSize,
                cellSize, new double[]{xll, yll}, noData, values);
    }

    /** Opens a raster from an ASCII Grid file. */
    public Layer(String name, String path) throws IOException {
        this.name = name;
        try (BufferedReader reader = new BufferedReader(new FileReader(path))) {
            this.nCols = Integer.parseInt(readHeaderValue(reader, "ncols"));
            this.nRows = Integer.parseInt(readHeaderValue(reader, "nrows"));
            this.xll = Double.parseDouble(readHeaderValue(reader, "xllcorner"));
            this.yll = Double.parseDouble(readHeaderValue(reader, "yllcorner"));
            this.cellSize = Double.parseDouble(readHeaderValue(reader, "cellsize"));
            this.noData = Double.parseDouble(readHeaderValue(reader, "NODATA_value"));
            this.values = new double[nRows][nCols];
            for (int row = 0; row < nRows; row++) {
                String line = reader.readLine();
                if (line == null) {
                    throw new IOException("Missing ASCII Grid data row " + (row + 1));
                }

                StringTokenizer tokens = new StringTokenizer(line);
                double[] rowValues = values[row];
                for (int col = 0; col < nCols; col++) {
                    if (!tokens.hasMoreTokens()) {
                        throw new IOException("Too few values in ASCII Grid data row " + (row + 1));
                    }
                    try {
                        rowValues[col] = Double.parseDouble(tokens.nextToken());
                    } catch (NumberFormatException e) {
                        throw new IOException("Invalid number in ASCII Grid data row " + (row + 1)
                                + ", column " + (col + 1), e);
                    }
                }
                if (tokens.hasMoreTokens()) {
                    throw new IOException("Too many values in ASCII Grid data row " + (row + 1));
                }
            }
        } catch (NumberFormatException e) {
            throw new IOException("Invalid number in ASCII Grid header", e);
        }
    }

    private static String readHeaderValue(BufferedReader reader, String keyword) throws IOException {
        String line = reader.readLine();
        if (line == null) {
            throw new IOException("Missing ASCII Grid header field: " + keyword);
        }

        line = line.trim();
        int length = keyword.length();
        if (line.length() <= length || !line.regionMatches(true, 0, keyword, 0, length)
                || !Character.isWhitespace(line.charAt(length))) {
            throw new IOException("Expected ASCII Grid header field: " + keyword);
        }
        return line.substring(length + 1).trim();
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
            writer.write("ncols " + nCols + "\n"
                    + "nrows " + nRows + "\n"
                    + "xllcorner " + xll + "\n"
                    + "yllcorner " + yll + "\n"
                    + "cellsize " + cellSize + "\n"
                    + "NODATA_value " + noData + "\n");

            for (double[] row : values) {
                for (int col = 0; col < row.length; col++) {
                    if (col > 0) {
                        writer.write(' ');
                    }
                    writer.write(Double.toString(row[col]));
                }
                writer.write('\n');
            }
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

    int columnAt(double x) {
        return (int) Math.floor((x - xll) / cellSize);
    }

    int rowAt(double y) {
        return nRows - 1 - (int) Math.floor((y - yll) / cellSize);
    }

    public String getName() { return name; }
    public int getNRows() { return nRows; }
    public int getNCols() { return nCols; }
    public double getCellSize() { return cellSize; }
    public double getNoData() { return noData; }
}
