package signalplanner;

import java.awt.Graphics;
import java.util.ArrayList;
import java.util.List;
import javax.swing.JPanel;

/** Draws a raster layer and the station locations on top of it. */
public class MapPanel extends JPanel {

    private Layer layer;
    private List<Station> stations = new ArrayList<>();

    public void showLayer(Layer layer) {
        this.layer = layer;
        repaint();
    }

    public void showStations(List<Station> stations) {
        this.stations = stations;
        repaint();
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        if (layer == null) {
            return;
        }
        // TODO: draw layer as greyscale (or as a BufferedImage)
        // TODO: draw each station as a marker at its row/col
    }
}
