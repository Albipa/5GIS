package signalplanner;

import javax.swing.SwingUtilities;

import kth.gis5g.ui.MainFrame;

/** Entry point: opens the 5GIS workbench on the SpotFind tab. */
public class Main {
    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            MainFrame frame = new MainFrame();
            frame.selectSpotFind();
            frame.setVisible(true);
        });
    }
}
