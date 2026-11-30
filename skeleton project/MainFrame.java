package signalplanner;

import java.awt.BorderLayout;
import java.io.IOException;
import java.io.PrintWriter;
import java.util.ArrayList;
import java.util.List;
import javax.swing.JButton;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JTextField;

/** Main window: open raster, set parameters, run planning, export results. */
public class MainFrame extends JFrame {

    private Layer elevation;
    private List<Station> selected = new ArrayList<>();

    private MapPanel mapPanel = new MapPanel();
    private JTextField kField = new JTextField("5", 4);
    private JTextField antennaField = new JTextField("10", 4);
    private JTextField rangeField = new JTextField("500", 4);

    public MainFrame() {
        super("Signal Site Planner");
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setSize(900, 700);

        JButton openButton = new JButton("Open raster");
        JButton runButton = new JButton("Run");
        JButton exportButton = new JButton("Export");
        openButton.addActionListener(e -> openRaster());
        runButton.addActionListener(e -> runPlanning());
        exportButton.addActionListener(e -> exportResults());

        JPanel controls = new JPanel();
        controls.add(openButton);
        controls.add(kField);
        controls.add(antennaField);
        controls.add(rangeField);
        controls.add(runButton);
        controls.add(exportButton);
        // TODO: add labels for K / antenna height / range

        add(controls, BorderLayout.NORTH);
        add(mapPanel, BorderLayout.CENTER);
    }

    /** Lets the user pick an .asc file and loads it as the elevation layer. */
    private void openRaster() {
        JFileChooser chooser = new JFileChooser();
        if (chooser.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
            try {
                elevation = new Layer("elevation", chooser.getSelectedFile().getPath());
                mapPanel.showLayer(elevation);
            } catch (IOException ex) {
                JOptionPane.showMessageDialog(this, "Could not read raster: " + ex.getMessage());
            }
        }
    }

    /** Reads the parameters and runs the three processing steps. */
    private void runPlanning() {
        if (elevation == null) {
            JOptionPane.showMessageDialog(this, "Open a raster first.");
            return;
        }
        int k = Integer.parseInt(kField.getText());
        double antennaHeight = Double.parseDouble(antennaField.getText());
        double range = Double.parseDouble(rangeField.getText());

        SitePlanner planner = new SitePlanner(antennaHeight, range);
        List<Station> candidates = planner.findCandidates(elevation);
        for (Station s : candidates) {
            planner.computeCoverage(s, elevation);
        }
        selected = planner.selectBest(candidates, k);

        Layer coverage = planner.coverageMap(selected, elevation);
        mapPanel.showLayer(coverage);
        mapPanel.showStations(selected);

        double percent = planner.coveredPercent(selected, elevation);
        JOptionPane.showMessageDialog(this, String.format("Area covered: %.1f %%", percent));
    }

    /** Writes the selected stations to CSV and the coverage map to ASCII Grid. */
    private void exportResults() {
        // TODO: let the user choose an output folder
        try (PrintWriter csv = new PrintWriter("stations.csv")) {
            csv.println("id,x,y,row,col,ground_height,antenna_height");
            // TODO: one line per station, x/y via elevation.getX(col) / elevation.getY(row)
        } catch (IOException ex) {
            JOptionPane.showMessageDialog(this, "Export failed: " + ex.getMessage());
        }
        // TODO: new SitePlanner(...).coverageMap(selected, elevation).save("coverage.asc");
    }
}
