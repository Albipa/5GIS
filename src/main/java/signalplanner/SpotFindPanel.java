package signalplanner;

import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ExecutionException;
import javax.imageio.ImageIO;
import javax.swing.BorderFactory;
import javax.swing.ButtonGroup;
import javax.swing.JButton;
import javax.swing.JComboBox;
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
import kth.gis5g.view.RasterView;

/** SpotFind workspace for loading rasters, planning sites and exporting results. */
public final class SpotFindPanel extends JPanel {
    private static final long serialVersionUID = 1L;
    private static final int AUTO_STRIDE_SMALL_CELLS = 250_000;
    private static final int AUTO_STRIDE_MEDIUM_CELLS = 4_000_000;
    private static final String FIXED_STATION_COUNT = "Fixed station count";
    private static final String TARGET_COVERAGE = "Target coverage";
    private static final String AUTO_STRIDE = "auto";
    private static final Color IMPORTED_STATION_COLOR = new Color(0x2858BE);

    private record PlanningResult(
            List<Station> stations, BitSet coverageMask, BufferedImage coverageImage, String summary) {}

    private Layer elevation;
    private Raster cityRaster;
    private boolean usingCityRaster = true;
    private BitSet coverageMask;
    private List<StationCsv.Location> importedStations = List.of();
    private List<Station> selected = List.of();
    private BufferedImage elevationImage;
    private BufferedImage coverageImage;
    private SwingWorker<PlanningResult, Void> planningWorker;

    private final RasterView mapPanel = new RasterView();
    private JPanel mapView;
    private final JToggleButton elevationView = new JToggleButton("Elevation", true);
    private final JToggleButton coverageView = new JToggleButton("Coverage");
    private final JLabel resultSummary = new JLabel();
    private final JLabel importSummary = new JLabel();
    private final JPanel elevationImportLegend = legendItem("Imported station", IMPORTED_STATION_COLOR);
    private final JPanel coverageImportLegend = legendItem("Imported station", IMPORTED_STATION_COLOR);
    private final CardLayout legendLayout = new CardLayout();
    private final JPanel mapLegend = new JPanel(legendLayout);
    private final JComboBox<String> planningMode = new JComboBox<>(new String[]{FIXED_STATION_COUNT, TARGET_COVERAGE});
    private final JTextField kField = new JTextField("5", 4);
    private final JTextField targetField = new JTextField("80", 4);
    private final JTextField antennaField = new JTextField("10", 4);
    private final JTextField radiusField = new JTextField("50", 4);
    private final JTextField strideField = new JTextField(AUTO_STRIDE, 4);
    private final JButton openButton = new JButton("Open raster");
    private final JButton useCityRasterButton = new JButton("Use city map");
    private final JButton importStationsButton = new JButton("Import stations...");
    private final JButton clearStationsButton = new JButton("Clear imported stations");
    private final JButton runButton = new JButton("Run");
    private final JButton exportButton = new JButton("Export");
    private final JButton saveImageButton = new JButton("Save Image...");
    private final JButton cancelButton = new JButton("Cancel");
    private final JProgressBar planningProgress = new JProgressBar();

    public SpotFindPanel() {
        super(new BorderLayout());

        openButton.addActionListener(e -> openRaster());
        useCityRasterButton.setEnabled(false);
        useCityRasterButton.setToolTipText("Use the latest city map from City Generator.");
        useCityRasterButton.addActionListener(e -> useCityRaster());
        importStationsButton.setEnabled(false);
        importStationsButton.setToolTipText("Load a CSV with x,y or zero-based row,col columns for the current raster.");
        importStationsButton.addActionListener(e -> chooseStationCsv());
        clearStationsButton.setEnabled(false);
        clearStationsButton.addActionListener(e -> setImportedStations(List.of()));
        runButton.addActionListener(e -> runPlanning());
        exportButton.addActionListener(e -> exportResults());
        saveImageButton.addActionListener(e -> chooseSaveImage());
        saveImageButton.setEnabled(false);
        cancelButton.setEnabled(false);
        cancelButton.addActionListener(e -> {
            if (planningWorker != null) {
                planningWorker.cancel(true);
            }
        });

        JPanel controls = new JPanel(new FlowLayout(FlowLayout.LEADING));
        controls.add(openButton);
        controls.add(useCityRasterButton);
        JLabel modeLabel = new JLabel("Mode");
        modeLabel.setLabelFor(planningMode);
        controls.add(modeLabel);
        controls.add(planningMode);
        CardLayout inputLayout = new CardLayout();
        JPanel modeInput = new JPanel(inputLayout);
        modeInput.add(labeledInput("New stations (K)", kField), FIXED_STATION_COUNT);
        kField.setToolTipText("Set K to 0 to calculate coverage from the imported stations alone.");
        modeInput.add(labeledInput("Target (%)", targetField), TARGET_COVERAGE);
        planningMode.addActionListener(e -> inputLayout.show(modeInput, (String) planningMode.getSelectedItem()));
        controls.add(modeInput);
        JLabel antennaLabel = new JLabel("Antenna height (m)");
        antennaLabel.setLabelFor(antennaField);
        controls.add(antennaLabel);
        controls.add(antennaField);
        JLabel radiusLabel = new JLabel("Radius (m)");
        radiusLabel.setLabelFor(radiusField);
        controls.add(radiusLabel);
        controls.add(radiusField);
        JLabel strideLabel = new JLabel("Candidate stride");
        strideLabel.setLabelFor(strideField);
        strideField.setToolTipText("Auto uses stride 1 for small maps, 2 for medium maps, and 4 for large maps.");
        controls.add(strideLabel);
        controls.add(strideField);
        JPanel actions = new JPanel(new FlowLayout(FlowLayout.LEADING));
        actions.add(importStationsButton);
        actions.add(clearStationsButton);
        actions.add(runButton);
        actions.add(exportButton);
        actions.add(saveImageButton);
        actions.add(cancelButton);
        actions.add(importSummary);
        JPanel toolbar = new JPanel(new BorderLayout());
        toolbar.add(controls, BorderLayout.NORTH);
        toolbar.add(actions, BorderLayout.SOUTH);

        planningProgress.setString("Loading... Calculating coverage");
        planningProgress.setStringPainted(true);
        planningProgress.setVisible(false);

        add(toolbar, BorderLayout.NORTH);
        mapView = createMapView();
        add(mapView, BorderLayout.CENTER);
        add(planningProgress, BorderLayout.SOUTH);
    }

    private static JPanel labeledInput(String text, JTextField field) {
        JPanel input = new JPanel(new FlowLayout(FlowLayout.LEADING, 4, 0));
        JLabel label = new JLabel(text);
        label.setLabelFor(field);
        input.add(label);
        input.add(field);
        return input;
    }

    private JPanel createMapView() {
        mapPanel.setLegendVisible(false);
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
        elevationLegend.add(elevationImportLegend);
        JPanel coverageLegend = new JPanel(new FlowLayout(FlowLayout.LEADING, 12, 6));
        coverageLegend.add(legendItem("Covered house", MapPanel.COVERED_HOUSE_COLOR));
        coverageLegend.add(legendItem("Covered road", MapPanel.COVERED_ROAD_COLOR));
        coverageLegend.add(legendItem("Uncovered", MapPanel.UNCOVERED_COLOR));
        coverageLegend.add(legendItem("No data", MapPanel.NO_DATA_COLOR));
        coverageLegend.add(legendItem("Selected station", MapPanel.STATION_COLOR));
        coverageLegend.add(coverageImportLegend);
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
        if (elevation == null) {
            return;
        }
        boolean showCoverage = coverageView.isSelected();
        mapPanel.setDisplayImage(showCoverage ? coverageImage : elevationImage);
        List<RasterView.MarkerPoint> markers = new ArrayList<>();
        List<RasterView.RadiusCircle> circles = new ArrayList<>();
        if (showCoverage) {
            for (int i = 0; i < selected.size(); i++) {
                Station station = selected.get(i);
                Color color = i < importedStations.size() ? IMPORTED_STATION_COLOR : MapPanel.STATION_COLOR;
                markers.add(new RasterView.MarkerPoint(station.getRow(), station.getCol(), "", color));
                circles.add(new RasterView.RadiusCircle(station.getRow(), station.getCol(), station.getRadius(), color));
            }
        } else {
            for (StationCsv.Location station : importedStations) {
                markers.add(new RasterView.MarkerPoint(station.row(), station.col(), "", IMPORTED_STATION_COLOR));
            }
        }
        mapPanel.setMarkers(markers);
        mapPanel.setRadiusCircles(circles);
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
        setElevation(Layer.readOnlyView(cityRaster), true);
    }

    private void setElevation(Layer input, boolean fromCity) {
        elevationImage = MapPanel.renderElevation(input);
        elevation = input;
        Raster viewRaster = fromCity ? cityRaster : input.rasterView();
        mapPanel.setRaster(viewRaster, elevationImage);
        saveImageButton.setEnabled(elevationImage != null);
        usingCityRaster = fromCity;
        mapLegend.setVisible(true);
        setImportedStations(List.of());
        updateCityRasterButton();
    }

    private void setImportedStations(List<StationCsv.Location> stations) {
        importedStations = stations;
        boolean hasStations = !stations.isEmpty();
        importSummary.setText(hasStations ? "Imported stations " + stations.size() : "");
        elevationImportLegend.setVisible(hasStations);
        coverageImportLegend.setVisible(hasStations);
        coverageMask = null;
        coverageImage = null;
        selected = List.of();
        resultSummary.setText("");
        elevationView.setSelected(true);
        coverageView.setEnabled(false);
        updateMapView();
        updateImportButtons();
    }

    private void updateImportButtons() {
        boolean available = elevation != null && !planningProgress.isVisible();
        importStationsButton.setEnabled(available);
        clearStationsButton.setEnabled(available && !importedStations.isEmpty());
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

    private void chooseStationCsv() {
        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle("Import stations for the current raster");
        chooser.setFileFilter(new FileNameExtensionFilter("Station CSV (*.csv)", "csv"));
        if (chooser.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
            try {
                importStations(chooser.getSelectedFile().toPath());
            } catch (IOException ex) {
                JOptionPane.showMessageDialog(this, ex.getMessage(), "Station import failed", JOptionPane.ERROR_MESSAGE);
            }
        }
    }

    void importStations(Path path) throws IOException {
        if (elevation == null) {
            throw new IOException("Generate a city or open a raster before importing stations.");
        }
        setImportedStations(StationCsv.read(path, elevation));
    }

    /** Reads the parameters and runs the planning calculations in the background. */
    private void runPlanning() {
        if (elevation == null) {
            JOptionPane.showMessageDialog(this, "Generate a city or open a raster first.");
            return;
        }
        boolean targetMode = TARGET_COVERAGE.equals(planningMode.getSelectedItem());
        int k;
        double targetPercent;
        double antennaHeight;
        double radius;
        int stride;
        try {
            k = targetMode ? 0 : Integer.parseInt(kField.getText());
            targetPercent = targetMode ? Double.parseDouble(targetField.getText()) : 0;
            antennaHeight = Double.parseDouble(antennaField.getText());
            radius = Double.parseDouble(radiusField.getText());
            stride = targetMode || k > 0 ? parseCandidateStride(strideField.getText(), elevation) : 1;
        } catch (NumberFormatException ex) {
            String message = targetMode
                    ? "Enter numbers for target coverage, antenna height and radius, and a valid candidate stride."
                    : "Enter a whole number for K and numbers for antenna height, radius and candidate stride.";
            JOptionPane.showMessageDialog(this, message);
            return;
        }
        if (targetMode && !(targetPercent > 0 && targetPercent <= 100)) {
            JOptionPane.showMessageDialog(this, "Target coverage must be greater than 0% and at most 100%.");
            return;
        }
        if (!(radius > 0) || !Double.isFinite(radius)) {
            JOptionPane.showMessageDialog(this, "Radius must be finite and positive.");
            return;
        }
        if (!Double.isFinite(antennaHeight)) {
            JOptionPane.showMessageDialog(this, "Antenna height must be finite.");
            return;
        }
        List<StationCsv.Location> locations = importedStations;
        if (!checkMemoryBudget(elevation, radius, stride, targetMode ? Integer.MAX_VALUE : k, locations.size())) {
            return;
        }

        Layer input = elevation;
        int previewWidth = elevationImage.getWidth();
        int previewHeight = elevationImage.getHeight();
        planningWorker = new SwingWorker<>() {
            @Override
            protected PlanningResult doInBackground() {
                SitePlanner planner = new SitePlanner(antennaHeight, radius);
                List<Station> existingStations = locations.stream()
                        .map(location -> location.toStation(input, antennaHeight, radius)).toList();
                SitePlanner.CancellationCheck cancellation = () -> {
                    if (isCancelled()) {
                        throw new CancellationException("SpotFind planning was cancelled");
                    }
                };
                SitePlanner.OptimizedPlan plan;
                String summary;
                if (targetMode) {
                    plan = planner.planForCoverage(input, stride, targetPercent, existingStations, cancellation,
                            this::setProgress);
                    summary = formatTargetSummary(plan, targetPercent, locations.size());
                } else {
                    plan = planner.planBest(input, k, stride, existingStations, cancellation, this::setProgress);
                    summary = String.format(Locale.ROOT, "Coverage %.1f%%   |   %s",
                            plan.coveredPercent(), formatStationSummary(plan, locations.size()));
                }
                BufferedImage resultImage = MapPanel.renderCoverage(input, plan.coveredMask(),
                        previewWidth, previewHeight);
                return new PlanningResult(plan.stations(), plan.coveredMask(), resultImage, summary);
            }

            @Override
            protected void done() {
                setPlanningInProgress(false);
                planningWorker = null;
                if (elevation != input || importedStations != locations) {
                    return;
                }
                try {
                    PlanningResult result = get();
                    selected = result.stations();
                    coverageMask = result.coverageMask();
                    coverageImage = result.coverageImage();
                    resultSummary.setText(result.summary());
                    coverageView.setEnabled(true);
                    coverageView.setSelected(true);
                    updateMapView();
                } catch (ExecutionException ex) {
                    Throwable cause = ex.getCause();
                    if (cause instanceof OutOfMemoryError) {
                        coverageMask = null;
                        coverageImage = null;
                        selected = List.of();
                        coverageView.setEnabled(false);
                        elevationView.setSelected(true);
                        updateMapView();
                        JOptionPane.showMessageDialog(SpotFindPanel.this,
                                "SpotFind ran out of memory. Increase candidate stride, reduce the radius, "
                                        + "or use a smaller raster.",
                                "Insufficient memory", JOptionPane.ERROR_MESSAGE);
                    } else {
                        JOptionPane.showMessageDialog(SpotFindPanel.this, "Planning failed: " + cause,
                                "Planning failed", JOptionPane.ERROR_MESSAGE);
                    }
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                    JOptionPane.showMessageDialog(SpotFindPanel.this, "Could not retrieve the planning result.",
                            "Planning interrupted", JOptionPane.ERROR_MESSAGE);
                } catch (CancellationException ex) {
                    resultSummary.setText("Planning cancelled");
                }
            }
        };

        planningWorker.addPropertyChangeListener(event -> {
            if ("progress".equals(event.getPropertyName())) {
                int progress = (Integer) event.getNewValue();
                planningProgress.setIndeterminate(false);
                planningProgress.setValue(progress);
                planningProgress.setString("Planning... " + progress + "%");
            }
        });
        setPlanningInProgress(true);
        planningWorker.execute();
    }

    private static int parseCandidateStride(String value, Layer layer) {
        String normalized = value.trim().toLowerCase(Locale.ROOT);
        if (AUTO_STRIDE.equals(normalized)) {
            long cells = (long) layer.getNRows() * layer.getNCols();
            return cells <= AUTO_STRIDE_SMALL_CELLS ? 1
                    : cells <= AUTO_STRIDE_MEDIUM_CELLS ? 2 : 4;
        }
        int stride = Integer.parseInt(normalized);
        if (stride < 1) {
            throw new NumberFormatException("Candidate stride must be positive");
        }
        return stride;
    }

    private boolean checkMemoryBudget(Layer layer, double radius, int stride, int requestedStations, int imported) {
        long cells = (long) layer.getNRows() * layer.getNCols();
        if (cells > Integer.MAX_VALUE) {
            JOptionPane.showMessageDialog(this,
                    "This raster exceeds SpotFind's supported in-memory cell count. Use a smaller raster.",
                    "Raster too large", JOptionPane.ERROR_MESSAGE);
            return false;
        }
        long rows = layer.getNRows();
        long cols = layer.getNCols();
        long candidateRows = (rows + stride - 1) / stride;
        long candidateCols = (cols + stride - 1) / stride;
        long candidateCapacity = requestedStations > 0 ? candidateRows * candidateCols : 0;
        long stationCapacity = Math.min(candidateCapacity, Math.max(0, requestedStations));
        double radiusCells = radius / layer.getCellSize();
        long reach = Double.isFinite(radiusCells)
                ? Math.min((long) radiusCells, Math.max(rows, cols)) : Math.max(rows, cols);
        long windowCells = Math.min(rows, reach * 2 + 1) * Math.min(cols, reach * 2 + 1);
        long previewCells = Math.min(rows, MapPanel.MAX_PREVIEW_HEIGHT)
                * Math.min(cols, MapPanel.MAX_PREVIEW_WIDTH);
        long estimatedBytes = saturatingAdd(
                saturatingAdd(saturatingMultiply(candidateCapacity, 16),
                        saturatingMultiply(stationCapacity + imported, 64)),
                saturatingAdd((cells + 7) / 8,
                        saturatingAdd((windowCells + 7) / 8, saturatingMultiply(previewCells, 4))));
        long used = Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory();
        long available = Math.max(0, Runtime.getRuntime().maxMemory() - used);
        long guardedEstimate = saturatingMultiply(estimatedBytes, 13) / 10;
        if (guardedEstimate <= available * 0.7) {
            return true;
        }
        JOptionPane.showMessageDialog(this,
                String.format(Locale.ROOT,
                        "Estimated SpotFind workspace is %.0f MiB, but only %.0f MiB of heap is available. "
                                + "Increase candidate stride, reduce the radius, or use a smaller raster.",
                        guardedEstimate / (1024.0 * 1024.0), available / (1024.0 * 1024.0)),
                "Insufficient memory", JOptionPane.ERROR_MESSAGE);
        return false;
    }

    private static long saturatingMultiply(long first, long second) {
        try {
            return Math.multiplyExact(first, second);
        } catch (ArithmeticException exception) {
            return Long.MAX_VALUE;
        }
    }

    private static long saturatingAdd(long first, long second) {
        try {
            return Math.addExact(first, second);
        } catch (ArithmeticException exception) {
            return Long.MAX_VALUE;
        }
    }

    private static String formatTargetSummary(SitePlanner.OptimizedPlan plan, double targetPercent, int imported) {
        if (!plan.hasValidCells()) {
            return "No valid elevation cells";
        }
        String format = plan.targetReached()
                ? "Target %s%% reached   |   Coverage %.1f%%   |   %s"
                : "Target %s%% unreachable   |   Maximum coverage %.1f%%   |   %s";
        String stations = imported == 0 && plan.targetReached()
                ? "Recommended stations " + plan.stations().size() : formatStationSummary(plan, imported);
        return String.format(Locale.ROOT, format, targetPercent, plan.coveredPercent(), stations);
    }

    private static String formatStationSummary(SitePlanner.OptimizedPlan plan, int imported) {
        int total = plan.stations().size();
        return imported == 0 ? "Stations " + total
                : String.format(Locale.ROOT, "Stations %d (%d imported, %d new)", total, imported, total - imported);
    }

    private void setPlanningInProgress(boolean inProgress) {
        openButton.setEnabled(!inProgress);
        planningMode.setEnabled(!inProgress);
        kField.setEnabled(!inProgress);
        targetField.setEnabled(!inProgress);
        antennaField.setEnabled(!inProgress);
        radiusField.setEnabled(!inProgress);
        strideField.setEnabled(!inProgress);
        runButton.setEnabled(!inProgress);
        exportButton.setEnabled(!inProgress);
        cancelButton.setEnabled(inProgress);
        planningProgress.setIndeterminate(inProgress);
        if (inProgress) {
            planningProgress.setValue(0);
            planningProgress.setString("Planning...");
        }
        planningProgress.setVisible(inProgress);
        updateCityRasterButton();
        updateImportButtons();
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
        if (coverageMask == null) {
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
        try (BufferedWriter csv = new BufferedWriter(new FileWriter(new File(outputFolder, "stations.csv")));
                BufferedWriter grid = new BufferedWriter(new FileWriter(new File(outputFolder, "coverage.asc")))) {
            csv.write("id,x,y,row,col,ground_height,antenna_height");
            csv.newLine();
            int id = 1;
            for (Station station : selected) {
                int row = station.getRow();
                int col = station.getCol();
                csv.write(id + "," + elevation.getX(col) + "," + elevation.getY(row)
                        + "," + row + "," + col + "," + station.getGroundHeight()
                        + "," + station.getAntennaHeight());
                csv.newLine();
                id++;
            }
            writeCoverageGrid(grid, elevation, coverageMask);
        } catch (IOException ex) {
            JOptionPane.showMessageDialog(this, "Export failed: " + ex.getMessage());
        }
    }

    static void writeCoverageGrid(BufferedWriter writer, Layer elevation, BitSet coverageMask) throws IOException {
        int rows = elevation.getNRows();
        int cols = elevation.getNCols();
        double cellSize = elevation.getCellSize();
        writer.write("ncols " + cols);
        writer.newLine();
        writer.write("nrows " + rows);
        writer.newLine();
        writer.write("xllcorner " + (elevation.getX(0) - cellSize / 2));
        writer.newLine();
        writer.write("yllcorner " + (elevation.getY(rows - 1) - cellSize / 2));
        writer.newLine();
        writer.write("cellsize " + cellSize);
        writer.newLine();
        writer.write("NODATA_value " + elevation.getNoData());
        writer.newLine();
        for (int row = 0; row < rows; row++) {
            for (int col = 0; col < cols; col++) {
                if (col > 0) {
                    writer.write(' ');
                }
                double elevationValue = elevation.getValue(row, col);
                if (elevationValue == elevation.getNoData() || Double.isNaN(elevationValue)) {
                    writer.write(Double.toString(elevation.getNoData()));
                } else {
                    writer.write(coverageMask.get(row * cols + col) ? '1' : '0');
                }
            }
            writer.newLine();
        }
    }
}
