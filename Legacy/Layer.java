package se.kth.ag2411.mapalgebra;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.awt.image.BufferedImage;
import java.awt.image.WritableRaster;
import java.util.ArrayList;
import java.util.Random;
import java.util.HashMap;

public class Layer {

	// Attributes
	public String name;
	public int nRows;
	public int nCols;
	public double[] origin = new double[2];
	public double resolution;
	public double[][] values;
	public double nullValue;


	// Constructor
	public Layer(String layerName, String fileName) {
		this.name = layerName;
		try {

			File rFile = new File(fileName);
			FileReader fReader = new FileReader(rFile);
			BufferedReader bReader = new BufferedReader(fReader);

			String text;

			text = bReader.readLine();
			while (text != null) {
				nCols = Integer.parseInt(text.substring(5).trim());

				text = bReader.readLine();
				nRows = Integer.parseInt(text.substring(5).trim());

				text = bReader.readLine();
				origin[0] = Double.parseDouble(text.substring(9).trim());

				text = bReader.readLine();
				origin[1] = Double.parseDouble(text.substring(9).trim());

				text = bReader.readLine();
				resolution = Double.parseDouble(text.substring(8).trim());

				text = bReader.readLine();
				nullValue = Double.parseDouble(text.substring(12).trim());

				values = new double[nRows][nCols];

				for (int i = 0; i < nRows; i++) { // Takeshi check this code pls
					text = bReader.readLine();
					String[] numbers = text.trim().split("\\s+");
					for (int j = 0; j < nCols; j++) {
						values[i][j] = Double.parseDouble(numbers[j]);	
					}
				}
				text = bReader.readLine();
			}
			bReader.close();



		} catch (Exception e) {
			e.printStackTrace();
		}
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

	// Save output
	public void save(String outputfileName) {

		try {
			File file = new File(outputfileName);
			FileWriter fWriter = new FileWriter(file);
			fWriter.write("ncols         "+nCols+"\n");
			fWriter.write("nrows         "+nRows+"\n");
			fWriter.write("xllcorner     "+(int)origin[0]+"\n");
			fWriter.write("yllcorner     "+(int)origin[1]+"\n");
			fWriter.write("cellsize      "+(int)resolution+"\n");
			fWriter.write("NODATA_value  "+(int)nullValue+"\n");
			for (int i = 0; i < nRows; i++) {
				for (int j = 0; j < nCols; j++) {
					fWriter.write(values[i][j] + " ");	
				}
				fWriter.write("\n");
			}

			fWriter.close();



		} catch (Exception e) {
			e.printStackTrace();
		}

	}


	public BufferedImage toImage() {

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
					if (max == min) {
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

	public Layer localSum(Layer inLayer, String outLayerName) {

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


		Layer outLayer = new Layer(outLayerName, nRows, nCols, origin, resolution, nullValue);

		for (int i = 0; i < nRows; i++) {
			for (int j = 0; j < nCols; j++) {

				if (values[i][j] == nullValue ||
						inLayer.values[i][j] == inLayer.nullValue) {
					outLayer.values[i][j] = nullValue;

				} else {
					outLayer.values[i][j] =
							values[i][j] + inLayer.values[i][j];
				}
			}
		}
		return outLayer;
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


private double getMax() { 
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
	return max; 
}

private double getMin() {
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
	return min;
}

}
