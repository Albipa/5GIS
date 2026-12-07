package signalplanner;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Insets;
import java.awt.RenderingHints;
import java.awt.geom.Ellipse2D;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.util.BitSet;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.JPanel;

import kth.gis5g.view.ColorRamp;

/** Draws a raster layer and the station locations on top of it. */
public class MapPanel extends JPanel {

    static final int MAX_PREVIEW_WIDTH = 1600;
    static final int MAX_PREVIEW_HEIGHT = 1200;
    static final Color COVERED_HOUSE_COLOR = new Color(0x238B79);
    static final Color COVERED_ROAD_COLOR = new Color(0x66BB6A);
    static final Color UNCOVERED_COLOR = new Color(0xA8A8A8);
    static final Color NO_DATA_COLOR = new Color(0xE2E9F1);
    static final Color STATION_COLOR = new Color(0xC95016);

    private BufferedImage layerImage;
    private List<Station> stations = List.of();
    private double cellSize = 1;

    public MapPanel() {
        setBackground(new Color(0xF5F7FA));
        setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
    }

    void showMap(BufferedImage image, List<Station> stations, double cellSize) {
        if (!Double.isFinite(cellSize) || cellSize <= 0) {
            throw new IllegalArgumentException("Cell size must be finite and positive");
        }
        layerImage = image;
        this.stations = stations;
        this.cellSize = cellSize;
        repaint();
    }

    static BufferedImage renderElevation(Layer layer) {
        int rows = layer.getNRows();
        int cols = layer.getNCols();
        if (rows == 0 || cols == 0) {
            return null;
        }
        double minimum = Double.POSITIVE_INFINITY;
        double maximum = Double.NEGATIVE_INFINITY;
        for (int row = 0; row < rows; row++) {
            for (int col = 0; col < cols; col++) {
                double value = layer.getValue(row, col);
                if (Double.isFinite(value) && value != layer.getNoData() && value > 0) {
                    minimum = Math.min(minimum, value);
                    maximum = Math.max(maximum, value);
                }
            }
        }
        ColorRamp ramp = minimum == Double.POSITIVE_INFINITY
                ? new ColorRamp(0, 0) : new ColorRamp(minimum, maximum);
        int[] dimensions = previewDimensions(cols, rows);
        BufferedImage image = new BufferedImage(dimensions[0], dimensions[1], BufferedImage.TYPE_INT_ARGB);
        int[] pixels = ((DataBufferInt) image.getRaster().getDataBuffer()).getData();
        for (int row = 0; row < dimensions[1]; row++) {
            int sourceRow = Math.min(rows - 1, (int) ((row + 0.5) * rows / dimensions[1]));
            for (int col = 0; col < dimensions[0]; col++) {
                int sourceCol = Math.min(cols - 1, (int) ((col + 0.5) * cols / dimensions[0]));
                pixels[row * dimensions[0] + col] =
                        ramp.argbForValue(layer.getValue(sourceRow, sourceCol), layer.getNoData());
            }
        }
        return image;
    }

    static BufferedImage renderCoverage(Layer elevation, BitSet covered, int width, int height) {
        if (elevation == null || covered == null || width <= 0 || height <= 0) {
            return null;
        }

        int rows = elevation.getNRows();
        int cols = elevation.getNCols();
        int[] dimensions = previewDimensions(cols, rows);
        int imageWidth = Math.min(width, dimensions[0]);
        int imageHeight = Math.min(height, dimensions[1]);
        BufferedImage image = new BufferedImage(imageWidth, imageHeight, BufferedImage.TYPE_INT_ARGB);
        int[] pixels = ((DataBufferInt) image.getRaster().getDataBuffer()).getData();
        double minimum = Double.POSITIVE_INFINITY;
        double maximum = Double.NEGATIVE_INFINITY;
        for (int row = 0; row < rows; row++) {
            for (int col = 0; col < cols; col++) {
                double value = elevation.getValue(row, col);
                if (Double.isFinite(value) && value != elevation.getNoData() && value > 0) {
                    minimum = Math.min(minimum, value);
                    maximum = Math.max(maximum, value);
                }
            }
        }
        ColorRamp ramp = minimum == Double.POSITIVE_INFINITY
                ? new ColorRamp(0, 0) : new ColorRamp(minimum, maximum);
        for (int row = 0; row < imageHeight; row++) {
            int sourceRow = Math.min(rows - 1, (int) ((row + 0.5) * rows / imageHeight));
            for (int col = 0; col < imageWidth; col++) {
                int sourceCol = Math.min(cols - 1, (int) ((col + 0.5) * cols / imageWidth));
                int cell = sourceRow * cols + sourceCol;
                int elevationPixel = ramp.argbForValue(
                        elevation.getValue(sourceRow, sourceCol), elevation.getNoData());
                if ((elevationPixel >>> 24) == 0) {
                    continue;
                }
                Color base;
                if (!covered.get(cell)) {
                    base = UNCOVERED_COLOR;
                } else {
                    base = elevation.getValue(sourceRow, sourceCol) > 0
                            ? COVERED_HOUSE_COLOR : COVERED_ROAD_COLOR;
                }
                int shade = ((elevationPixel & 0xFF) - 128) / 5;
                int red = base.getRed() + shade;
                int green = base.getGreen() + shade;
                int blue = base.getBlue() + shade;
                pixels[row * imageWidth + col] = 0xFF000000 | (red << 16) | (green << 8) | blue;
            }
        }
        return image;
    }

    private static int[] previewDimensions(int width, int height) {
        double scale = Math.min(1.0, Math.min(
                (double) MAX_PREVIEW_WIDTH / width, (double) MAX_PREVIEW_HEIGHT / height));
        return new int[]{Math.max(1, (int) Math.round(width * scale)),
                Math.max(1, (int) Math.round(height * scale))};
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        if (layerImage == null) {
            return;
        }
        int cols = layerImage.getWidth();
        int rows = layerImage.getHeight();
        Insets insets = getInsets();
        int availableWidth = getWidth() - insets.left - insets.right;
        int availableHeight = getHeight() - insets.top - insets.bottom;
        if (availableWidth <= 0 || availableHeight <= 0) {
            return;
        }
        double scale = Math.min((double) availableWidth / cols, (double) availableHeight / rows);
        int width = Math.max(1, (int) Math.round(cols * scale));
        int height = Math.max(1, (int) Math.round(rows * scale));
        int left = insets.left + (availableWidth - width) / 2;
        int top = insets.top + (availableHeight - height) / 2;

        Graphics2D mapGraphics = (Graphics2D) g.create();
        mapGraphics.setColor(NO_DATA_COLOR);
        mapGraphics.fillRect(left, top, width, height);
        mapGraphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        mapGraphics.drawImage(layerImage, left, top, width, height, this);

        double cellWidth = (double) width / cols;
        double cellHeight = (double) height / rows;
        double mapScale = Math.min(cellWidth, cellHeight);
        mapGraphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        for (Station station : stations) {
            int x = left + (int) ((station.getCol() + 0.5) * cellWidth);
            int y = top + (int) ((station.getRow() + 0.5) * cellHeight);
            drawStationRadius(mapGraphics, station, x, y, mapScale);
            drawStation(mapGraphics, x, y);
        }
        mapGraphics.dispose();
    }

    private void drawStationRadius(Graphics2D graphics, Station station, int x, int y, double mapScale) {
        if (!Double.isFinite(station.getRadius()) || station.getRadius() <= 0) {
            return;
        }
        double radiusPixels = station.getRadius() / cellSize * mapScale;
        Ellipse2D circle = new Ellipse2D.Double(
                x - radiusPixels, y - radiusPixels, radiusPixels * 2, radiusPixels * 2);
        graphics.setStroke(new BasicStroke(3));
        graphics.setColor(Color.WHITE);
        graphics.draw(circle);
        graphics.setStroke(new BasicStroke(1));
        graphics.setColor(STATION_COLOR);
        graphics.draw(circle);
    }

    private static void drawStation(Graphics graphics, int x, int y) {
        graphics.setColor(Color.WHITE);
        graphics.fillOval(x - 6, y - 6, 12, 12);
        graphics.setColor(STATION_COLOR);
        graphics.fillOval(x - 4, y - 4, 8, 8);
    }
}
