package se.kth.ag2411.mapalgebra;

import java.io.BufferedReader;
import java.io.File;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.awt.image.BufferedImage;
import java.awt.image.WritableRaster;
import java.util.ArrayList;
import java.util.Random;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

public class Layer {
	private static final int DEFAULT_DECIMAL_PLACES = 6;

	// Attributes
	public String name;
	public int nRows;
	public int nCols;
	public double[] origin = new double[2];
	public double resolution;
	public double[][] values;
	public double nullValue;


	// MODIFIED (generator project): Parse validated ASCII grids with explicit errors,
	// case-insensitive headers, centre origins, and wrapped value rows.
	public Layer(String layerName, String fileName) {
		this.name = layerName;
		File file = new File(fileName);
		try (BufferedReader reader = Files.newBufferedReader(file.toPath(), StandardCharsets.UTF_8)) {
			readAsciiGrid(reader, file);
		} catch (IOException e) {
			throw new IllegalArgumentException("Unable to read ASCII grid '" + fileName + "': " + e.getMessage(), e);
		}
	}

	private void readAsciiGrid(BufferedReader reader, File file) throws IOException {
		Map<String, Double> header = new HashMap<>();
		String[] headerKeys = {"ncols", "nrows", "cellsize", "nodata_value",
				"xllcorner", "xllcenter", "yllcorner", "yllcenter"};
		int lineNumber = 0;
		for (int i = 0; i < 6; i++) {
			String line = reader.readLine();
			lineNumber++;
			if (line == null) {
				throw gridError(file, lineNumber, "expected six header entries");
			}
			String[] parts = line.trim().split("\\s+", 2);
			if (parts.length != 2) {
				throw gridError(file, lineNumber, "expected a header key and value");
			}
			String key = parts[0].toLowerCase(Locale.ROOT);
			boolean recognized = false;
			for (String headerKey : headerKeys) {
				if (headerKey.equals(key)) {
					recognized = true;
					break;
				}
			}
			if (!recognized) {
				throw gridError(file, lineNumber, "unknown header '" + parts[0] + "'");
			}
			if (header.containsKey(key)) {
				throw gridError(file, lineNumber, "duplicate header '" + key + "'");
			}
			try {
				header.put(key, Double.parseDouble(parts[1].trim()));
			} catch (NumberFormatException e) {
				throw gridError(file, lineNumber, "invalid number for '" + key + "': " + parts[1], e);
			}
		}

		if (!header.containsKey("ncols") || !header.containsKey("nrows")
				|| !header.containsKey("cellsize") || !header.containsKey("nodata_value")) {
			throw gridError(file, lineNumber, "missing required grid header");
		}
		if (header.containsKey("xllcorner") == header.containsKey("xllcenter")
				|| header.containsKey("yllcorner") == header.containsKey("yllcenter")) {
			throw gridError(file, lineNumber, "provide exactly one x origin and one y origin");
		}

		double columns = header.get("ncols");
		double rows = header.get("nrows");
		if (columns < 1 || columns != Math.rint(columns) || rows < 1 || rows != Math.rint(rows)
				|| columns > Integer.MAX_VALUE || rows > Integer.MAX_VALUE) {
			throw gridError(file, lineNumber, "ncols and nrows must be positive integers");
		}
		nCols = (int) columns;
		nRows = (int) rows;
		if (nRows > Integer.MAX_VALUE / nCols) {
			throw gridError(file, lineNumber, "grid cell count exceeds the supported size");
		}
		resolution = header.get("cellsize");
		if (!Double.isFinite(resolution) || resolution <= 0) {
			throw gridError(file, lineNumber, "cellsize must be a finite positive number");
		}
		nullValue = header.get("nodata_value");
		origin[0] = header.containsKey("xllcorner") ? header.get("xllcorner")
				: header.get("xllcenter") - resolution / 2.0;
		origin[1] = header.containsKey("yllcorner") ? header.get("yllcorner")
				: header.get("yllcenter") - resolution / 2.0;
		values = new double[nRows][nCols];

		int totalValues = nRows * nCols;
		int index = 0;
		String line;
		while ((line = reader.readLine()) != null) {
			lineNumber++;
			String trimmed = line.trim();
			if (trimmed.isEmpty()) {
				continue;
			}
			String[] cells = trimmed.split("\\s+");
			for (String cell : cells) {
				if (index >= totalValues) {
					throw gridError(file, lineNumber, "more values than the declared grid dimensions");
				}
				try {
					values[index / nCols][index % nCols] = Double.parseDouble(cell);
				} catch (NumberFormatException e) {
					throw gridError(file, lineNumber, "invalid cell value '" + cell + "'", e);
				}
				index++;
			}
		}
		if (index != totalValues) {
			throw gridError(file, lineNumber, "expected " + totalValues + " cell values but found " + index);
		}
	}

	private IllegalArgumentException gridError(File file, int lineNumber, String message) {
		return new IllegalArgumentException("Invalid ASCII grid '" + file.getPath() + "' at line "
				+ lineNumber + ": " + message);
	}

	private IllegalArgumentException gridError(File file, int lineNumber, String message, Exception cause) {
		return new IllegalArgumentException("Invalid ASCII grid '" + file.getPath() + "' at line "
				+ lineNumber + ": " + message, cause);
	}

	public Layer(String name, int nRows, int nCols,
			double[] origin, double resolution,
			double nullValue) {

		this.name = name;
		this.nRows = nRows;
		this.nCols = nCols;
		this.origin = origin.clone();
		this.resolution = resolution;
		this.nullValue = nullValue;

		this.values = new double[nRows][nCols];
	}

	public Layer(String name, int nRows, int nCols, double[] origin,
			double resolution, double nullValue, double[][] values) {
		this.name = name;
		this.nRows = nRows;
		this.nCols = nCols;
		this.origin = origin.clone();
		this.resolution = resolution;
		this.nullValue = nullValue;
		this.values = values;
	}

	// MODIFIED (generator project): Add deep-copy and blank-grid helpers while retaining
	// both legacy constructors and public raster fields.
	public Layer copy() {
		return copy(name);
	}

	public Layer copy(String copyName) {
		Layer copy = new Layer(copyName, nRows, nCols, origin, resolution, nullValue);
		for (int row = 0; row < nRows; row++) {
			System.arraycopy(values[row], 0, copy.values[row], 0, nCols);
		}
		return copy;
	}

	public Layer blank() {
		return blank(name);
	}

	public Layer blank(String blankName) {
		return blank(blankName, nRows, nCols, origin, resolution, nullValue);
	}

	public static Layer blank(String name, int nRows, int nCols,
			double[] origin, double resolution, double nullValue) {
		Layer blank = new Layer(name, nRows, nCols, origin, resolution, nullValue);
		for (int row = 0; row < nRows; row++) {
			for (int col = 0; col < nCols; col++) {
				blank.values[row][col] = nullValue;
			}
		}
		return blank;
	}

	public static Layer blankLike(Layer template, String name) {
		if (template == null) {
			throw new IllegalArgumentException("Template layer must not be null");
		}
		return template.blank(name);
	}

	// Print output
	public void print() { 

		System.out.println("ncols         "+nCols); 
		System.out.println("nrows         "+nRows); 
		System.out.println("xllcorner     "+origin[0]); 
		System.out.println("yllcorner     "+origin[1]); 
		System.out.println("cellsize      "+resolution); 
		System.out.println("NODATA_value  " + nullValue); 

		for (int i = 0; i < nRows; i++) { 
			for (int j = 0; j < nCols; j++) { 
				System.out.print(values[i][j] + " ");
			} 
			System.out.print("\n");
		}  
	} 

	// MODIFIED (generator project): Preserve fractional metadata and provide explicit,
	// locale-independent decimal precision without removing the legacy save signature.
	public void save(String outputfileName) {
		save(outputfileName, DEFAULT_DECIMAL_PLACES);
	}

	public void save(String outputfileName, int decimalPlaces) {
		if (decimalPlaces < 0 || decimalPlaces > 15) {
			throw new IllegalArgumentException("Decimal places must be between 0 and 15");
		}
		File file = new File(outputfileName);
		try (BufferedWriter writer = Files.newBufferedWriter(file.toPath(), StandardCharsets.UTF_8)) {
			writer.write("ncols         " + nCols);
			writer.newLine();
			writer.write("nrows         " + nRows);
			writer.newLine();
			writer.write("xllcorner     " + format(origin[0], decimalPlaces));
			writer.newLine();
			writer.write("yllcorner     " + format(origin[1], decimalPlaces));
			writer.newLine();
			writer.write("cellsize      " + format(resolution, decimalPlaces));
			writer.newLine();
			writer.write("NODATA_value  " + format(nullValue, decimalPlaces));
			writer.newLine();
			for (int row = 0; row < nRows; row++) {
				for (int col = 0; col < nCols; col++) {
					if (col > 0) {
						writer.write(' ');
					}
					writer.write(format(values[row][col], decimalPlaces));
				}
				writer.newLine();
			}
		} catch (IOException e) {
			throw new IllegalArgumentException("Unable to write ASCII grid '" + outputfileName
					+ "': " + e.getMessage(), e);
		}
	}

	private String format(double value, int decimalPlaces) {
		return String.format(Locale.ROOT, "%." + decimalPlaces + "f", value);
	}


	public BufferedImage toImage() {
		// MODIFIED (generator project): Render nodata-only rasters with a safe neutral intensity.

		BufferedImage image = new BufferedImage(nCols, nRows, BufferedImage.TYPE_INT_RGB);
		WritableRaster raster = image.getRaster();

		double max = getMax();
		double min = getMin();

		// For each value
		for (int i = 0; i < nRows; i++) { 
			for (int j = 0; j < nCols; j++) { 

				// Get the value
				double value = values[i][j];
				int[] color = new int[3];

				// If the value is null
				if (Double.isNaN(value) || value == nullValue) {
					// NoData -> red
					color[0] = 255; // Red
					color[1] = 0;   // Green
					color[2] = 0;   // Blue
				}
				else {
					int intensity;
					if (Double.isNaN(max) || Double.isNaN(min) || max == min) {
						intensity = 128;
					} else {
						intensity = (int) (255 * (max - value) / (max - min));
						// Get the intensity of the value
					}
					color[0] = intensity;
					color[1] = intensity;
					color[2] = intensity;
				}

				// Color the pixel with the intensity
				raster.setPixel(j, i, color);
				//}
			} 
		}  

		return image;

	}

	public BufferedImage toImage(double[] valuesOfInterest) {

		BufferedImage image = new BufferedImage(nCols, nRows, BufferedImage.TYPE_INT_RGB);
		WritableRaster raster = image.getRaster();

		Random random = new Random(); // Random object

		int[][] colors = new int[valuesOfInterest.length][3]; // Colors array

		for (int i = 0; i < valuesOfInterest.length; i++) { // For every value in value of interest
			for (int j = 0; j < 3; j++) {
				colors[i][j] = random.nextInt(256); // Assign a color to the value
			}
		}

		for (int i = 0; i < nRows; i++) { // For each value in the array
			for (int j = 0; j < nCols; j++) {

				double value = values[i][j]; // Get the value
				int[] color = {255, 255, 255}; // Default color of white
				int[] nullValueColor = {255, 128, 12};

				if (value == nullValue) {
					color = nullValueColor;
				}


				else if (value != nullValue) { // If the value is not empty
					for (int k = 0; k < valuesOfInterest.length; k++) {
						if (value == valuesOfInterest[k]) { // If value is of interest
							color = colors[k]; // assign the value a color
							break;
						}
					}
				}
				raster.setPixel(j, i, color); // set the value to the color
			}
		}

		return image;
	}

	// MODIFIED (generator project): Reject null inputs, align origins, and propagate NaN as nodata.
	public Layer localSum(Layer inLayer, String outLayerName) {
		if (inLayer == null) {
			throw new IllegalArgumentException("Input layer must not be null");
		}

		// Checking dimensions
		if (nRows != inLayer.nRows || nCols != inLayer.nCols) {
			System.out.println("Error: Raster dimensions do not match!");
			System.out.println("First layer: " + nRows + " rows, " + nCols + " columns");
			System.out.println("Second layer: " + inLayer.nRows + " rows, " + inLayer.nCols + " columns");

			return null;
		}

		// Checking resolution
		if (resolution != inLayer.resolution) {
			System.out.println("Error: Raster resolutions do not match!");
			return null;
		}
		if (origin[0] != inLayer.origin[0] || origin[1] != inLayer.origin[1]) {
			System.out.println("Error: Raster origins do not match!");
			return null;
		}


		Layer outLayer = new Layer(outLayerName, nRows, nCols, origin, resolution, nullValue);

		for (int i = 0; i < nRows; i++) {
			for (int j = 0; j < nCols; j++) {

				if (isNoData(values[i][j], nullValue)
						|| isNoData(inLayer.values[i][j], inLayer.nullValue)) {
					outLayer.values[i][j] = nullValue;

				} else {
					outLayer.values[i][j] =
							values[i][j] + inLayer.values[i][j];
				}
			}
		}
		return outLayer;
	}

	// MODIFIED (generator project): Provide convenience sum overloads and centralize
	// nodata-aware cell checks while preserving localSum's original signature.
	public Layer sum(Layer inLayer) {
		return localSum(inLayer, name + " + " + (inLayer == null ? "null" : inLayer.name));
	}

	public Layer sum(Layer inLayer, String outLayerName) {
		return localSum(inLayer, outLayerName);
	}

	// MODIFIED (generator project): Add equal-width quantization because the legacy
	// map algebra has no quantizer; retain grid and Nodata behavior through blank().
	public Layer quantize(int classes, String outLayerName) {
		if (classes <= 0) {
			throw new IllegalArgumentException("Class count must be positive");
		}

		for (int row = 0; row < nRows; row++) {
			for (int col = 0; col < nCols; col++) {
				double value = values[row][col];
				if (!isNoData(value, nullValue) && !Double.isFinite(value)) {
					throw new IllegalArgumentException("Cannot quantize non-finite value at row "
							+ row + ", column " + col);
				}
			}
		}

		double min = getMin();
		double max = getMax();
		Layer output = blank(outLayerName);
		if (Double.isNaN(min) || Double.isNaN(max)) {
			return output;
		}

		if (min == max) {
			for (int row = 0; row < nRows; row++) {
				for (int col = 0; col < nCols; col++) {
					double value = values[row][col];
					if (!isNoData(value, nullValue)) {
						output.values[row][col] = 1;
					}
				}
			}
			return output;
		}

		double scale = Math.max(Math.abs(min), Math.abs(max));
		double scaledMin = min / scale;
		double scaledRange = max / scale - scaledMin;
		for (int row = 0; row < nRows; row++) {
			for (int col = 0; col < nCols; col++) {
				double value = values[row][col];
				if (isNoData(value, nullValue)) {
					continue;
				}
				double fraction = (value / scale - scaledMin) / scaledRange;
				if (fraction >= 1.0) {
					output.values[row][col] = classes;
					continue;
				}
				int classIndex = (int) Math.floor(fraction * classes) + 1;
				output.values[row][col] = Math.max(1, Math.min(classes, classIndex));
			}
		}
		return output;
	}

	private boolean isNoData(double value, double noDataValue) {
		return Double.isNaN(value) || value == noDataValue;
	}

public Layer focalVariety(int r, boolean isSquare,
			String outLayerName) {

		Layer outLayer = new Layer(outLayerName, nRows, nCols,
				origin, resolution, nullValue);

		for (int i = 0; i < nRows; i++) {
			for (int j = 0; j < nCols; j++) {

				ArrayList<Double> neighborhood = buildNeighborhood(i, j, r, isSquare);
				ArrayList<Double> uniqueValues = new ArrayList<>();

				boolean hasNoData = false;

				for (double value : neighborhood) {

					// Check for NoData
					if (value == nullValue || Double.isNaN(value)) {
						hasNoData = true;
						break;

					} else if (!uniqueValues.contains(value)) {
						uniqueValues.add(value);
					}
				}

				// Assign output value
				if (hasNoData) {
					outLayer.values[i][j] = nullValue;

				} else {
					outLayer.values[i][j] = uniqueValues.size();
				}
			}
		}
		return outLayer;
	}



public Layer zonalMinimum(Layer zoneLayer, String outLayerName) {

	// Checking dimensions
	if (nRows != zoneLayer.nRows || nCols != zoneLayer.nCols) {
		System.out.println("Error: Raster dimensions do not match!");
		System.out.println("First layer: " + nRows + " rows, " + nCols + " columns");
		System.out.println("Second layer: " + zoneLayer.nRows + " rows, " + zoneLayer.nCols + " columns");

		return null;
	}

	// Checking resolution
	if (resolution != zoneLayer.resolution) {
		System.out.println("Raster resolutions do not match!");
		return null;
	}

	Layer outLayer = new Layer(outLayerName, nRows, nCols, origin, resolution, nullValue);
	HashMap<Double, Double> minimums = new HashMap<>();
	HashMap<Double, Boolean> noDataZones = new HashMap<>();

	// FInding minimum value in every zone
	for (int i = 0; i < nRows; i++) {
		for (int j = 0; j < nCols; j++) {

			double zone = zoneLayer.values[i][j];
			double value = values[i][j];

			// NoData check

			if (zone == zoneLayer.nullValue || Double.isNaN(zone)) {
				continue;
			}

			if (value == nullValue || Double.isNaN(value)) {
				// Mark zone as containing NoData
				noDataZones.put(zone, true);

			} else {
				// Calculate minimum only for valid values
				if (!minimums.containsKey(zone)) {

					minimums.put(zone, value);

				} else {

					double currentMin = minimums.get(zone);

					if (value < currentMin) {

						minimums.put(zone, value);
					}
				}
			}
		}
	}

	// Taking minimum and assigning to cell
	for (int i = 0; i < nRows; i++) {

		for (int j = 0; j < nCols; j++) {

			double zone = zoneLayer.values[i][j];

			// CHANGED: NoData check for invalid zone
			if (zone == zoneLayer.nullValue || Double.isNaN(zone)) {

				outLayer.values[i][j] = nullValue;

				// NEW: Make the entire zone NoData
			} else if (noDataZones.containsKey(zone)) {

				outLayer.values[i][j] = nullValue;

			} else {

				// Unchanged: Assign minimum to valid zones
				outLayer.values[i][j] = minimums.get(zone);
			}
		}
	}

	return outLayer;
}




// building neighbourhood (keep private!)	

private ArrayList<Double> buildNeighborhood(int row, int col, int r, boolean isSquare) {

	ArrayList<Double> neighborhood = new ArrayList<>();

	for (int a = -r; a <= r; a++) {
		for (int b = -r; b <= r; b++) {

			// Check whether cell belongs to the circle
			boolean outsideCircle = !isSquare && (a * a + b * b > r * r);

			if (outsideCircle) {
				continue;
			}

			int i = row + a;
			int j = col + b;

			// Check raster boundaries
			boolean outside = i < 0 || i >= nRows ||
					j < 0 || j >= nCols;

					if (outside) {
						neighborhood.add(nullValue);

					} else {
						neighborhood.add(values[i][j]);
					}
		}
	}
	return neighborhood;
}


// MODIFIED (generator project): Expose extrema and return NaN for an all-nodata grid.
public double getMax() { 
	double max = Double.NEGATIVE_INFINITY; 
	for (int i = 0; i < nRows; i++) { 
		for (int j = 0; j < nCols; j++) {
			double value = values[i][j];

			if (!Double.isNaN(value) && value != nullValue) {
				if (value > max) {
					max = value;
				}
			} 
		} 
	} 
	return max == Double.NEGATIVE_INFINITY ? Double.NaN : max; 
}

public double getMin() {
	double min = Double.POSITIVE_INFINITY;
	for (int i=0; i < nRows; i++) {
		for (int j=0; j <nCols; j++) {
			double value = values[i][j];

			if (!Double.isNaN(value) && value != nullValue) {
				if (value < min) {
					min = value;
				}
			}
		}
	}
	return min == Double.POSITIVE_INFINITY ? Double.NaN : min;
}

}
