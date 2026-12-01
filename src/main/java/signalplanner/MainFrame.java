package signalplanner;

import java.awt.BorderLayout;
import java.io.File;
import java.io.IOException;
import java.io.PrintWriter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutionException;
import javax.swing.JButton;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.JTextField;
import javax.swing.SwingWorker;

/** Main window: open raster, set parameters, run planning, export results. */
public class MainFrame extends JFrame {

    private Layer elevation;
    private Layer coverage;
    private List<Station> selected = new ArrayList<>();

    private MapPanel mapPanel = new MapPanel();
    private JTextField kField = new JTextField("5", 4);
    private JTextField antennaField = new JTextField("10", 4);
    private JTextField radiusField = new JTextField("500", 4);
    private final JButton openButton = new JButton("Open raster");
    private final JButton runButton = new JButton("Run");
    private final JButton exportButton = new JButton("Export");
    private final JProgressBar planningProgress = new JProgressBar();

    public MainFrame() {
        super("Signal Site Planner");
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setSize(900, 700);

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

        planningProgress.setString("Loading... Calculating coverage");
        planningProgress.setStringPainted(true);
        planningProgress.setVisible(false);

        add(controls, BorderLayout.NORTH);
        add(mapPanel, BorderLayout.CENTER);
        add(planningProgress, BorderLayout.SOUTH);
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

    /** Reads the parameters and runs the planning calculations in the background. */
    private void runPlanning() {
        if (elevation == null) {
            JOptionPane.showMessageDialog(this, "Open a raster first.");
            return;
        }
        int k;
        double antennaHeight;
        double radius;
        try {
            k = Integer.parseInt(kField.getText());
            antennaHeight = Double.parseDouble(antennaField.getText());
            radius = Double.parseDouble(radiusField.getText());
        } catch (NumberFormatException ex) {
            JOptionPane.showMessageDialog(this, "Enter a whole number for K and numbers for antenna height and radius.");
            return;
        }

        Layer input = elevation;
        record PlanningResult(List<Station> stations, Layer coverage, double coveredPercent) {}

        SwingWorker<PlanningResult, Void> worker = new SwingWorker<>() {
            @Override
            protected PlanningResult doInBackground() {
                SitePlanner planner = new SitePlanner(antennaHeight, radius);
                List<Station> candidates = planner.findCandidates(input);
                for (Station station : candidates) {
                    planner.computeCoverage(station, input);
                }
                List<Station> stations = planner.selectBest(candidates, k);
                Layer coverageMap = planner.coverageMap(stations, input);
                double coveredPercent = planner.coveredPercent(stations, input);
                return new PlanningResult(stations, coverageMap, coveredPercent);
            }

            @Override
            protected void done() {
                setPlanningInProgress(false);
                try {
                    PlanningResult result = get();
                    selected = result.stations();
                    coverage = result.coverage();
                    mapPanel.showLayer(coverage);
                    mapPanel.showStations(selected);
                    JOptionPane.showMessageDialog(MainFrame.this,
                            String.format(Locale.ROOT, "Area covered: %.1f %%", result.coveredPercent()));
                } catch (ExecutionException ex) {
                    JOptionPane.showMessageDialog(MainFrame.this, "Planning failed: " + ex.getCause(),
                            "Planning failed", JOptionPane.ERROR_MESSAGE);
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                    JOptionPane.showMessageDialog(MainFrame.this, "Could not retrieve the planning result.",
                            "Planning interrupted", JOptionPane.ERROR_MESSAGE);
                }
            }
        };

        setPlanningInProgress(true);
        worker.execute();
    }

    private void setPlanningInProgress(boolean inProgress) {
        openButton.setEnabled(!inProgress);
        runButton.setEnabled(!inProgress);
        exportButton.setEnabled(!inProgress);
        planningProgress.setIndeterminate(inProgress);
        planningProgress.setVisible(inProgress);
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
