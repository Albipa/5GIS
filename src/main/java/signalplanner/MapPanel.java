package signalplanner;

import java.awt.Color;
import java.awt.Graphics;
import java.awt.image.BufferedImage;
import java.awt.image.WritableRaster;
import java.util.ArrayList;
import java.util.List;
import javax.swing.JPanel;

/** Draws a raster layer and the station locations on top of it. */
public class MapPanel extends JPanel {

    private BufferedImage layerImage;
    private List<Station> stations = new ArrayList<>();

    public void showLayer(Layer layer) {
        layerImage = layer == null ? null : renderLayer(layer);
        repaint();
    }

    private static BufferedImage renderLayer(Layer layer) {
        int rows = layer.getNRows();
        int cols = layer.getNCols();
        if (rows == 0 || cols == 0) {
            return null;
        }

        double noData = layer.getNoData();
        double min = Double.POSITIVE_INFINITY;
        double max = Double.NEGATIVE_INFINITY;
        for (int row = 0; row < rows; row++) {
            for (int col = 0; col < cols; col++) {
                double value = layer.getValue(row, col);
                if (value != noData && Double.isFinite(value)) {
                    min = Math.min(min, value);
                    max = Math.max(max, value);
                }
            }
        }

        BufferedImage image = new BufferedImage(cols, rows, BufferedImage.TYPE_INT_ARGB);
        WritableRaster raster = image.getRaster();
        int[] pixels = new int[cols];
        double range = max - min;
        for (int row = 0; row < rows; row++) {
            for (int col = 0; col < cols; col++) {
                double value = layer.getValue(row, col);
                if (value == noData || !Double.isFinite(value)) {
                    pixels[col] = 0;
                } else {
                    int gray = range == 0 ? 128 : (int) (255 * ((max - value) / range));
                    pixels[col] = 0xFF000000 | (gray << 16) | (gray << 8) | gray;
                }
            }
            raster.setDataElements(0, row, cols, 1, pixels);
        }
        return image;
    }

    public void showStations(List<Station> stations) {
        this.stations = stations;
        repaint();
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        if (layerImage == null) {
            return;
        }
        int cols = layerImage.getWidth();
        int rows = layerImage.getHeight();
        double scale = Math.min((double) getWidth() / cols, (double) getHeight() / rows);
        int width = Math.max(1, (int) Math.round(cols * scale));
        int height = Math.max(1, (int) Math.round(rows * scale));
        g.drawImage(layerImage, 0, 0, width, height, this);

        double cellWidth = (double) width / cols;
        double cellHeight = (double) height / rows;
        int markerRadius = 4;
        g.setColor(Color.RED);
        for (Station station : stations) {
            int x = (int) ((station.getCol() + 0.5) * cellWidth);
            int y = (int) ((station.getRow() + 0.5) * cellHeight);
            g.fillOval(x - markerRadius, y - markerRadius, 2 * markerRadius, 2 * markerRadius);
        }
    }
}
