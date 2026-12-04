package signalplanner;

import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.io.PrintWriter;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutionException;
import javax.imageio.ImageIO;
import javax.swing.BorderFactory;
import javax.swing.ButtonGroup;
import javax.swing.JButton;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.JTextField;
import javax.swing.JToggleButton;
import javax.swing.SwingWorker;
import javax.swing.filechooser.FileNameExtensionFilter;

import kth.gis5g.generator.Raster;

/** SpotFind workspace for loading rasters, planning sites and exporting results. */
public final class SpotFindPanel extends JPanel {
    private static final long serialVersionUID = 1L;

    private Layer elevation;
    private Raster cityRaster;
    private boolean usingCityRaster = true;
    private Layer coverage;
    private List<Station> selected = List.of();
    private BufferedImage elevationImage;
    private BufferedImage coverageImage;

    private final MapPanel mapPanel = new MapPanel();
    private JPanel mapView;
    private final JToggleButton elevationView = new JToggleButton("Elevation", true);
    private final JToggleButton coverageView = new JToggleButton("Coverage");
    private final JLabel resultSummary = new JLabel();
    private final CardLayout legendLayout = new CardLayout();
    private final JPanel mapLegend = new JPanel(legendLayout);
    private final JTextField kField = new JTextField("5", 4);
    private final JTextField antennaField = new JTextField("10", 4);
    private final JTextField radiusField = new JTextField("50", 4);
    private final JButton openButton = new JButton("Open raster");
    private final JButton useCityRasterButton = new JButton("Use city map");
    private final JButton runButton = new JButton("Run");
    private final JButton exportButton = new JButton("Export");
    private final JButton saveImageButton = new JButton("Save Image...");
    private final JProgressBar planningProgress = new JProgressBar();

    public SpotFindPanel() {
        super(new BorderLayout());

        openButton.addActionListener(e -> openRaster());
        useCityRasterButton.setEnabled(false);
        useCityRasterButton.setToolTipText("Use the latest city map from City Generator.");
        useCityRasterButton.addActionListener(e -> useCityRaster());
        runButton.addActionListener(e -> runPlanning());
        exportButton.addActionListener(e -> exportResults());
        saveImageButton.addActionListener(e -> chooseSaveImage());
        saveImageButton.setEnabled(false);

        JPanel controls = new JPanel();
        controls.add(openButton);
        controls.add(useCityRasterButton);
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
        controls.add(saveImageButton);

        planningProgress.setString("Loading... Calculating coverage");
        planningProgress.setStringPainted(true);
        planningProgress.setVisible(false);

        add(controls, BorderLayout.NORTH);
        mapView = createMapView();
        add(mapView, BorderLayout.CENTER);
        add(planningProgress, BorderLayout.SOUTH);
    }

    private JPanel createMapView() {
        ButtonGroup views = new ButtonGroup();
        views.add(elevationView);
        views.add(coverageView);
        coverageView.setEnabled(false);
        elevationView.addActionListener(e -> updateMapView());
        coverageView.addActionListener(e -> updateMapView());

        JPanel viewButtons = new JPanel(new FlowLayout(FlowLayout.LEADING, 8, 4));
        viewButtons.add(elevationView);
        viewButtons.add(coverageView);
        resultSummary.setBorder(BorderFactory.createEmptyBorder(0, 0, 0, 12));
        resultSummary.setToolTipText("Percentage of valid cells covered by at least one selected station");
        JPanel mapControls = new JPanel(new BorderLayout());
        mapControls.add(viewButtons, BorderLayout.WEST);
        mapControls.add(resultSummary, BorderLayout.EAST);

        JPanel elevationLegend = new JPanel(new FlowLayout(FlowLayout.LEADING, 12, 6));
        elevationLegend.add(new JLabel("Elevation (lighter = lower)"));
        elevationLegend.add(legendItem("No data", MapPanel.NO_DATA_COLOR));
        JPanel coverageLegend = new JPanel(new FlowLayout(FlowLayout.LEADING, 12, 6));
        coverageLegend.add(legendItem("Covered", MapPanel.COVERED_COLOR));
        coverageLegend.add(legendItem("Uncovered", MapPanel.UNCOVERED_COLOR));
        coverageLegend.add(legendItem("No data", MapPanel.NO_DATA_COLOR));
        coverageLegend.add(legendItem("Selected station", MapPanel.STATION_COLOR));
        mapLegend.add(elevationLegend, "Elevation");
        mapLegend.add(coverageLegend, "Coverage");
        mapLegend.setVisible(false);

        JPanel view = new JPanel(new BorderLayout());
        view.add(mapControls, BorderLayout.NORTH);
        view.add(mapPanel, BorderLayout.CENTER);
        view.add(mapLegend, BorderLayout.SOUTH);
        return view;
    }

    private static JPanel legendItem(String text, Color color) {
        JLabel swatch = new JLabel();
        swatch.setOpaque(true);
        swatch.setPreferredSize(new Dimension(13, 13));
        swatch.setBackground(color);
        swatch.setBorder(BorderFactory.createLineBorder(new Color(0x69727C)));

        JPanel item = new JPanel(new FlowLayout(FlowLayout.LEADING, 5, 0));
        item.add(swatch);
        item.add(new JLabel(text));
        return item;
    }

    private void updateMapView() {
        boolean showCoverage = coverageView.isSelected();
        mapPanel.showMap(showCoverage ? coverageImage : elevationImage, showCoverage ? selected : List.of());
        legendLayout.show(mapLegend, showCoverage ? "Coverage" : "Elevation");
    }

    public void setCityRaster(Raster raster) {
        cityRaster = raster;
        if (usingCityRaster) {
            useCityRaster();
        } else {
            updateCityRasterButton();
        }
    }

    private void useCityRaster() {
        setElevation(new Layer(cityRaster), true);
    }

    private void setElevation(Layer input, boolean fromCity) {
        elevationImage = MapPanel.renderElevation(input);
        elevation = input;
        saveImageButton.setEnabled(elevationImage != null);
        usingCityRaster = fromCity;
        coverage = null;
        coverageImage = null;
        selected = List.of();
        resultSummary.setText("");
        elevationView.setSelected(true);
        coverageView.setEnabled(false);
        mapLegend.setVisible(true);
        updateMapView();
        updateCityRasterButton();
    }

    private void updateCityRasterButton() {
        useCityRasterButton.setEnabled(cityRaster != null && !usingCityRaster && !planningProgress.isVisible());
    }

    /** Lets the user pick an .asc file and loads it as the elevation layer. */
    private void openRaster() {
        JFileChooser chooser = new JFileChooser();
        if (chooser.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
            try {
                setElevation(new Layer("elevation", chooser.getSelectedFile().getPath()), false);
            } catch (IOException ex) {
                JOptionPane.showMessageDialog(this, "Could not read raster: " + ex.getMessage());
            }
        }
    }

    /** Reads the parameters and runs the planning calculations in the background. */
    private void runPlanning() {
        if (elevation == null) {
            JOptionPane.showMessageDialog(this, "Generate a city or open a raster first.");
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
        BufferedImage inputImage = elevationImage;
        record PlanningResult(List<Station> stations, Layer coverage, double coveredPercent,
                              BufferedImage coverageImage) {}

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
                BufferedImage resultImage = MapPanel.renderCoverage(inputImage, coverageMap);
                return new PlanningResult(stations, coverageMap, coveredPercent, resultImage);
            }

            @Override
            protected void done() {
                setPlanningInProgress(false);
                if (elevation != input) {
                    return;
                }
                try {
                    PlanningResult result = get();
                    selected = result.stations();
                    coverage = result.coverage();
                    coverageImage = result.coverageImage();
                    resultSummary.setText(String.format(Locale.ROOT, "Coverage %.1f%%   |   Stations %d",
                            result.coveredPercent(), selected.size()));
                    coverageView.setEnabled(true);
                    coverageView.setSelected(true);
                    updateMapView();
                } catch (ExecutionException ex) {
                    JOptionPane.showMessageDialog(SpotFindPanel.this, "Planning failed: " + ex.getCause(),
                            "Planning failed", JOptionPane.ERROR_MESSAGE);
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                    JOptionPane.showMessageDialog(SpotFindPanel.this, "Could not retrieve the planning result.",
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
        updateCityRasterButton();
    }

    private void chooseSaveImage() {
        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle("Save SpotFind Map Image");
        chooser.setFileFilter(new FileNameExtensionFilter("PNG image (*.png)", "png"));
        chooser.setAcceptAllFileFilterUsed(false);
        chooser.setSelectedFile(new File("spotfind.png"));
        if (chooser.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) {
            return;
        }

        try {
            saveMapImage(chooser.getSelectedFile().toPath());
        } catch (IOException | IllegalArgumentException | IllegalStateException | SecurityException ex) {
            JOptionPane.showMessageDialog(this, "Image save failed: " + ex.getMessage(),
                    "Image save failed", JOptionPane.ERROR_MESSAGE);
        }
    }

    void saveMapImage(Path selectedPath) throws IOException {
        if (elevationImage == null) {
            throw new IllegalStateException("Open a raster or generate a city before saving an image.");
        }
        if (mapView.getWidth() <= 0 || mapView.getHeight() <= 0) {
            throw new IllegalStateException("The SpotFind map has no drawable size.");
        }

        Path outputPath = pngPath(selectedPath);
        BufferedImage image = new BufferedImage(mapView.getWidth(), mapView.getHeight(),
                BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = image.createGraphics();
        try {
            mapView.printAll(graphics);
        } finally {
            graphics.dispose();
        }
        if (!ImageIO.write(image, "png", outputPath.toFile())) {
            throw new IOException("No PNG image writer is available");
        }
    }

    private static Path pngPath(Path selectedPath) {
        if (selectedPath == null || selectedPath.getFileName() == null) {
            throw new IllegalArgumentException("An image file name must be selected");
        }
        Path absolutePath = selectedPath.toAbsolutePath().normalize();
        String fileName = absolutePath.getFileName().toString();
        if (!fileName.toLowerCase(Locale.ROOT).endsWith(".png")) {
            fileName += ".png";
        }
        return absolutePath.resolveSibling(fileName);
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
