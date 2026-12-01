package signalplanner;

import java.awt.BorderLayout;
import java.io.File;
import java.io.IOException;
import java.io.PrintWriter;
import java.util.ArrayList;
import java.util.List;
import javax.swing.JButton;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JTextField;

/** Main window: open raster, set parameters, run planning, export results. */
public class MainFrame extends JFrame {

    private Layer elevation;
    private Layer coverage;
    private List<Station> selected = new ArrayList<>();

    private MapPanel mapPanel = new MapPanel();
    private JTextField kField = new JTextField("5", 4);
    private JTextField antennaField = new JTextField("10", 4);
    private JTextField radiusField = new JTextField("500", 4);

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
        JLabel kLabel = new JLabel("K");
        kLabel.setLabelFor(kField);
        controls.add(kLabel);
        controls.add(kField);
        JLabel antennaLabel = new JLabel("Antenna height (m)");
        antennaLabel.setLabelFor(antennaField);
        controls.add(antennaLabel);
        controls.add(antennaField);
        JLabel radiusLabel = new JLabel("Radius (m)");
        radiusLabel.setLabelFor(radiusField);
        controls.add(radiusLabel);
        controls.add(radiusField);
        controls.add(runButton);
        controls.add(exportButton);

        add(controls, BorderLayout.NORTH);
        add(mapPanel, BorderLayout.CENTER);
    }

    /** Lets the user pick an .asc file and loads it as the elevation layer. */
    private void openRaster() {
        JFileChooser chooser = new JFileChooser();
        if (chooser.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
            try {
                elevation = new Layer("elevation", chooser.getSelectedFile().getPath());
                coverage = null;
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
        double radius = Double.parseDouble(radiusField.getText());

        SitePlanner planner = new SitePlanner(antennaHeight, radius);
        List<Station> candidates = planner.findCandidates(elevation);
        for (Station s : candidates) {
            planner.computeCoverage(s, elevation);
        }
        selected = planner.selectBest(candidates, k);

        coverage = planner.coverageMap(selected, elevation);
        mapPanel.showLayer(coverage);
        mapPanel.showStations(selected);

        double percent = planner.coveredPercent(selected, elevation);
        JOptionPane.showMessageDialog(this, String.format("Area covered: %.1f %%", percent));
    }

    /** Writes the selected stations to CSV and the coverage map to ASCII Grid. */
    private void exportResults() {
        if (coverage == null) {
            JOptionPane.showMessageDialog(this, "Run planning before exporting.");
            return;
        }
        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle("Choose Output Folder");
        chooser.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
        if (chooser.showDialog(this, "Select Folder") != JFileChooser.APPROVE_OPTION) {
            return;
        }

        File outputFolder = chooser.getSelectedFile();
        try (PrintWriter csv = new PrintWriter(new File(outputFolder, "stations.csv"))) {
            csv.println("id,x,y,row,col,ground_height,antenna_height");
            int id = 1;
            for (Station station : selected) {
                int row = station.getRow();
                int col = station.getCol();
                csv.println(id + "," + elevation.getX(col) + "," + elevation.getY(row)
                        + "," + row + "," + col + "," + station.getGroundHeight()
                        + "," + station.getAntennaHeight());
                id++;
            }
            coverage.save(new File(outputFolder, "coverage.asc").getPath());
        } catch (IOException ex) {
            JOptionPane.showMessageDialog(this, "Export failed: " + ex.getMessage());
        }
    }
}
