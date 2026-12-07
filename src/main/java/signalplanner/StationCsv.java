package signalplanner;

import java.io.BufferedReader;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Reads station locations against the active raster, including SpotFind's own exports. */
final class StationCsv {
    record Location(int row, int col, Double antennaHeight) {
        Station toStation(Layer elevation, double defaultAntennaHeight, double radius) {
            double height = antennaHeight == null ? defaultAntennaHeight : antennaHeight;
            return new Station(row, col, elevation.getValue(row, col), height, radius);
        }
    }

    private StationCsv() {}

    static List<Location> read(Path path, Layer elevation) throws IOException {
        try (BufferedReader reader = Files.newBufferedReader(path)) {
            String header = reader.readLine();
            if (header == null) {
                throw new IOException("The station CSV is empty.");
            }
            String[] headerFields = header.replaceFirst("^\uFEFF", "").toLowerCase(Locale.ROOT).split(",", -1);
            List<String> columns = new ArrayList<>();
            for (String field : headerFields) {
                columns.add(value(field));
            }
            int xColumn = columns.indexOf("x");
            int yColumn = columns.indexOf("y");
            int rowColumn = columns.indexOf("row");
            int colColumn = columns.indexOf("col");
            int heightColumn = columns.indexOf("antenna_height");
            boolean useCoordinates = xColumn >= 0 && yColumn >= 0;
            if (!useCoordinates && (rowColumn < 0 || colColumn < 0)) {
                throw new IOException("Expected x,y or row,col columns in the CSV header.");
            }

            List<Location> locations = new ArrayList<>();
            Set<Long> occupied = new HashSet<>();
            String line;
            int lineNumber = 1;
            while ((line = reader.readLine()) != null) {
                lineNumber++;
                if (line.isBlank()) {
                    continue;
                }
                String[] fields = line.split(",", -1);
                if (fields.length != columns.size()) {
                    throw new IOException("Line " + lineNumber + ": the field count does not match the header.");
                }
                try {
                    int row = useCoordinates ? elevation.rowAt(finiteNumber(value(fields[yColumn]), "y"))
                            : Integer.parseInt(value(fields[rowColumn]));
                    int col = useCoordinates ? elevation.columnAt(finiteNumber(value(fields[xColumn]), "x"))
                            : Integer.parseInt(value(fields[colColumn]));
                    if (row < 0 || row >= elevation.getNRows() || col < 0 || col >= elevation.getNCols()) {
                        throw new IllegalArgumentException("The station is outside the raster.");
                    }
                    double surface = elevation.getValue(row, col);
                    if (!Double.isFinite(surface) || surface == elevation.getNoData()) {
                        throw new IllegalArgumentException("The station is on a NoData cell.");
                    }
                    if (!occupied.add((long) row * elevation.getNCols() + col)) {
                        throw new IllegalArgumentException("A station already occupies this raster cell.");
                    }
                    String height = heightColumn < 0 ? "" : value(fields[heightColumn]);
                    Double antennaHeight = height.isEmpty() ? null : finiteNumber(height, "antenna_height");
                    locations.add(new Location(row, col, antennaHeight));
                } catch (IllegalArgumentException ex) {
                    throw new IOException("Line " + lineNumber + ": " + ex.getMessage(), ex);
                }
            }
            if (locations.isEmpty()) {
                throw new IOException("The CSV contains no stations.");
            }
            return List.copyOf(locations);
        }
    }

    private static double finiteNumber(String text, String column) {
        try {
            double number = Double.parseDouble(text);
            if (Double.isFinite(number)) {
                return number;
            }
        } catch (NumberFormatException ignored) {
            // Report the column along with the CSV line number.
        }
        throw new IllegalArgumentException(column + " must be a finite number.");
    }

    private static String value(String field) {
        String text = field.trim();
        if (text.length() >= 2 && text.startsWith("\"") && text.endsWith("\"")) {
            return text.substring(1, text.length() - 1).trim();
        }
        return text;
    }
}
