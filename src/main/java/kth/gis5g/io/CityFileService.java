package kth.gis5g.io;

import java.io.BufferedWriter;
import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Properties;

import kth.gis5g.generator.CityParams;
import kth.gis5g.generator.CityParams.HeightMode;
import kth.gis5g.generator.CityParams.SeedStyle;
import kth.gis5g.generator.Raster;
import se.kth.ag2411.mapalgebra.Layer;

public final class CityFileService {
    public static final String SWEREF99_TM_WKT = "PROJCS[\"SWEREF99_TM\",GEOGCS[\"GCS_SWEREF99\","
            + "DATUM[\"D_SWEREF99\",SPHEROID[\"GRS_1980\",6378137.0,298.257222101]],"
            + "PRIMEM[\"Greenwich\",0.0],UNIT[\"Degree\",0.0174532925199433]],"
            + "PROJECTION[\"Transverse_Mercator\"],PARAMETER[\"False_Easting\",500000.0],"
            + "PARAMETER[\"False_Northing\",0.0],PARAMETER[\"Central_Meridian\",15.0],"
            + "PARAMETER[\"Scale_Factor\",0.9996],PARAMETER[\"Latitude_Of_Origin\",0.0],"
            + "UNIT[\"Meter\",1.0],AUTHORITY[\"EPSG\",\"3006\"]]";

    private static final String FORMAT_NAME = "5gis-city";
    private static final String FORMAT_VERSION = "1";
    private static final String PARAMS_AVAILABLE = "cityParams.available";

    private CityFileService() {
    }

    public static Path asciiPath(Path selectedPath) {
        if (selectedPath == null || selectedPath.getFileName() == null) {
            throw new IllegalArgumentException("A city file name must be selected");
        }
        Path absolutePath = selectedPath.toAbsolutePath().normalize();
        String fileName = absolutePath.getFileName().toString();
        if (fileName.toLowerCase(Locale.ROOT).endsWith(".asc")) {
            return absolutePath;
        }
        if (fileName.isBlank()) {
            throw new IllegalArgumentException("A city file name must not be blank");
        }
        return absolutePath.resolveSibling(fileName + ".asc");
    }

    public static Path projectionPath(Path selectedPath) {
        return replaceAsciiExtension(asciiPath(selectedPath), ".prj");
    }

    public static Path propertiesPath(Path selectedPath) {
        return replaceAsciiExtension(asciiPath(selectedPath), ".properties");
    }

    public static void saveCity(Path selectedPath, Layer layer, CityParams params) throws IOException {
        if (layer == null) {
            throw new IllegalArgumentException("City layer must not be null");
        }
        Path ascii = asciiPath(selectedPath);
        layer.save(ascii.toString(), 1);
        Files.writeString(projectionPath(ascii), SWEREF99_TM_WKT + System.lineSeparator(),
                StandardCharsets.UTF_8);
        saveProperties(propertiesPath(ascii), params);
    }

    public static CityDocument loadCity(Path selectedPath) throws IOException {
        Path ascii = asciiPath(selectedPath);
        if (!Files.isRegularFile(ascii)) {
            throw new IllegalArgumentException("ASCII grid is not a readable file: " + ascii);
        }
        Layer layer = new Layer("city", ascii.toString());
        Path metadata = propertiesPath(ascii);
        CityParams params = Files.exists(metadata) ? loadProperties(metadata) : null;
        return new CityDocument(Raster.fromLayer(layer, params), params);
    }

    private static void saveProperties(Path path, CityParams params) throws IOException {
        Properties properties = new Properties();
        properties.setProperty("format", FORMAT_NAME);
        properties.setProperty("version", FORMAT_VERSION);
        properties.setProperty(PARAMS_AVAILABLE, Boolean.toString(params != null));
        if (params != null) {
            properties.setProperty("cityParams.widthMetres", Double.toString(params.widthMetres()));
            properties.setProperty("cityParams.heightMetres", Double.toString(params.heightMetres()));
            properties.setProperty("cityParams.cellSize", Double.toString(params.cellSize()));
            properties.setProperty("cityParams.numBlocks", Integer.toString(params.numBlocks()));
            properties.setProperty("cityParams.streetWidth", Double.toString(params.streetWidth()));
            properties.setProperty("cityParams.seed", Long.toString(params.seed()));
            properties.setProperty("cityParams.seedStyle", params.seedStyle().name());
            properties.setProperty("cityParams.jitter", Double.toString(params.jitter()));
            properties.setProperty("cityParams.lloydIterations", Integer.toString(params.lloydIterations()));
            properties.setProperty("cityParams.emptyFraction", Double.toString(params.emptyFraction()));
            properties.setProperty("cityParams.borderStreet", Boolean.toString(params.borderStreet()));
            properties.setProperty("cityParams.mode", params.mode().name());
            properties.setProperty("cityParams.baseHeight", Double.toString(params.baseHeight()));
            properties.setProperty("cityParams.centerBoost", Double.toString(params.centerBoost()));
            properties.setProperty("cityParams.noiseSigma", Double.toString(params.noiseSigma()));
            properties.setProperty("cityParams.floorHeight", Double.toString(params.floorHeight()));
            properties.setProperty("cityParams.maxHeight", Double.toString(params.maxHeight()));
        }
        try (BufferedWriter writer = Files.newBufferedWriter(path, StandardCharsets.UTF_8)) {
            properties.store(writer, "5GIS city metadata");
        }
    }

    private static CityParams loadProperties(Path path) throws IOException {
        Properties properties = new Properties();
        try (Reader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            properties.load(reader);
        }
        if (!FORMAT_NAME.equals(properties.getProperty("format"))
                || !FORMAT_VERSION.equals(properties.getProperty("version"))) {
            throw new IllegalArgumentException("Unsupported city properties format: " + path);
        }
        String available = properties.getProperty(PARAMS_AVAILABLE);
        if ("false".equalsIgnoreCase(available)) {
            return null;
        }
        if (!"true".equalsIgnoreCase(available)) {
            throw new IllegalArgumentException("Missing or invalid " + PARAMS_AVAILABLE + " in " + path);
        }

        try {
            return new CityParams(
                    parseDouble(properties, "cityParams.widthMetres"),
                    parseDouble(properties, "cityParams.heightMetres"),
                    parseDouble(properties, "cityParams.cellSize"),
                    parseInt(properties, "cityParams.numBlocks"),
                    parseDouble(properties, "cityParams.streetWidth"),
                    parseLong(properties, "cityParams.seed"),
                    parseEnum(properties, "cityParams.seedStyle", SeedStyle.class),
                    parseDouble(properties, "cityParams.jitter"),
                    parseInt(properties, "cityParams.lloydIterations"),
                    parseDouble(properties, "cityParams.emptyFraction"),
                    parseBoolean(properties, "cityParams.borderStreet"),
                    parseEnum(properties, "cityParams.mode", HeightMode.class),
                    parseDouble(properties, "cityParams.baseHeight"),
                    parseDouble(properties, "cityParams.centerBoost"),
                    parseDouble(properties, "cityParams.noiseSigma"),
                    parseDouble(properties, "cityParams.floorHeight"),
                    parseDouble(properties, "cityParams.maxHeight"));
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException("Invalid city parameters in '" + path + "': "
                    + exception.getMessage(), exception);
        }
    }

    private static String required(Properties properties, String key) {
        String value = properties.getProperty(key);
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Missing property '" + key + "'");
        }
        return value.trim();
    }

    private static double parseDouble(Properties properties, String key) {
        try {
            return Double.parseDouble(required(properties, key));
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException("Property '" + key + "' must be a number", exception);
        }
    }

    private static int parseInt(Properties properties, String key) {
        try {
            return Integer.parseInt(required(properties, key));
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException("Property '" + key + "' must be a whole number", exception);
        }
    }

    private static long parseLong(Properties properties, String key) {
        try {
            return Long.parseLong(required(properties, key));
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException("Property '" + key + "' must be a whole number", exception);
        }
    }

    private static boolean parseBoolean(Properties properties, String key) {
        String value = required(properties, key);
        if ("true".equalsIgnoreCase(value)) {
            return true;
        }
        if ("false".equalsIgnoreCase(value)) {
            return false;
        }
        throw new IllegalArgumentException("Property '" + key + "' must be true or false");
    }

    private static <T extends Enum<T>> T parseEnum(
            Properties properties, String key, Class<T> enumType) {
        String value = required(properties, key);
        try {
            return Enum.valueOf(enumType, value);
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException("Property '" + key + "' has an unknown value", exception);
        }
    }

    private static Path replaceAsciiExtension(Path asciiPath, String extension) {
        String fileName = asciiPath.getFileName().toString();
        return asciiPath.resolveSibling(fileName.substring(0, fileName.length() - 4) + extension);
    }

    public record CityDocument(Raster raster, CityParams cityParams) {
        public CityDocument {
            if (raster == null) {
                throw new IllegalArgumentException("City raster must not be null");
            }
        }
    }
}
