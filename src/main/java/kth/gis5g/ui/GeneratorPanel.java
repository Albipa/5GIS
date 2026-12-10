package kth.gis5g.ui;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.ExecutionException;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.SwingWorker;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

import kth.gis5g.generator.CityGenerator;
import kth.gis5g.generator.CityParams;
import kth.gis5g.generator.CityParams.HeightMode;
import kth.gis5g.generator.CityParams.SeedStyle;
import kth.gis5g.generator.ProgressListener;
import kth.gis5g.generator.Raster;
import kth.gis5g.project.Project;
import kth.gis5g.view.RasterView;

public final class GeneratorPanel extends JPanel implements ToolPanel {
    private static final long serialVersionUID = 1L;
    private static final long LARGE_RASTER_CELLS = 4_000_000L;

    private final JTextField widthField = field("150", "widthMetres",
            "Map width in metres. Use a positive number with a dot for decimals.");
    private final JTextField heightField = field("150", "heightMetres",
            "Map height in metres. Use a positive number with a dot for decimals.");
    private final JTextField cellSizeField = field("1", "cellSize",
            "Raster cell size in metres.");
    private final JLabel dimensionsLabel = new JLabel("Raster: 150 x 150 cells");
    private final JLabel mapWarningLabel = new JLabel(" ");

    private final JTextField blockCountField = field("40", "numBlocks",
            "Number of Voronoi blocks (building sites).");
    private final JComboBox<SeedStyle> seedStyleBox = new JComboBox<>(SeedStyle.values());
    private final JLabel jitterLabel = new JLabel("Jitter");
    private final JTextField jitterField = field("0.25", "jitter",
            "Jitter as a fraction of a seed-grid cell (0 to 0.5).");
    private final JLabel lloydIterationsLabel = new JLabel("Lloyd iterations");
    private final JTextField lloydIterationsField = field("0", "lloydIterations",
            "Relaxed seed style only: number of Lloyd iterations.");
    private final JTextField emptyFractionField = field("0.1", "emptyFraction",
            "Fraction of blocks left as open ground (0 to 1).");
    private final JCheckBox borderStreetBox = new JCheckBox("Street along map edge", true);

    private final JTextField streetWidthField = field("2", "streetWidth",
            "Street width in metres.");
    private final JLabel streetCellsLabel = new JLabel("Street width: 1.00 cells");
    private final JLabel streetWarningLabel = new JLabel(" ");

    private final JComboBox<HeightMode> heightModeBox = new JComboBox<>(HeightMode.values());
    private final JTextField baseHeightField = field("6", "baseHeight",
            "Base building height in metres.");
    private final JLabel centerBoostLabel = new JLabel("Centre boost (m)");
    private final JTextField centerBoostField = field("24", "centerBoost",
            "Additional height near the city centre, in metres.");
    private final JLabel noiseSigmaLabel = new JLabel("Noise sigma (m)");
    private final JTextField noiseSigmaField = field("2", "noiseSigma",
            "Gaussian height variation (standard deviation) in metres.");
    private final JTextField floorHeightField = field("3", "floorHeight",
            "Height increment per floor, in metres.");
    private final JTextField maxHeightField = field("60", "maxHeight",
            "Maximum building height, in metres.");

    private final JTextField seedField = field("1", "seed",
            "Random seed. Reusing the same seed reproduces the city.");
    private final JButton generateButton = new JButton("Generate");
    private final JButton resetButton = new JButton("Reset");
    private final JLabel errorLabel = new JLabel(" ");
    private final List<JComponent> inputs = new ArrayList<>();
    private final BiConsumer<Integer, Integer> progressConsumer;
    private final Consumer<Raster> cityGenerated;

    private Project project;
    private RasterView rasterView;
    private SwingWorker<Raster, ProgressUpdate> worker;
    private boolean darkTheme;

    public GeneratorPanel() {
        this((completed, total) -> { });
    }

    public GeneratorPanel(BiConsumer<Integer, Integer> progressConsumer) {
        this(progressConsumer, raster -> { });
    }

    GeneratorPanel(BiConsumer<Integer, Integer> progressConsumer, Consumer<Raster> cityGenerated) {
        this.progressConsumer = Objects.requireNonNull(progressConsumer, "Progress consumer must not be null");
        this.cityGenerated = Objects.requireNonNull(cityGenerated, "City callback must not be null");
        seedStyleBox.setSelectedItem(SeedStyle.JITTERED_GRID);
        heightModeBox.setSelectedItem(HeightMode.CITY_CENTER_FALLOFF);
        seedStyleBox.addActionListener(event -> updateBlockParameterVisibility());
        heightModeBox.addActionListener(event -> updateHeightParameterVisibility());
        buildPanel();
        updateBlockParameterVisibility();
        updateHeightParameterVisibility();
        updatePreview();
    }

    @Override
    public String getName() {
        return "City Generator";
    }

    @Override
    public JComponent getComponent() {
        return this;
    }

    @Override
    public void bind(Project project, RasterView rasterView) {
        if (project == null || rasterView == null) {
            throw new IllegalArgumentException("Project and raster view must not be null");
        }
        this.project = project;
        this.rasterView = rasterView;
    }

    public CityParams getParams() {
        return readParams();
    }

    public void setParams(CityParams params) {
        if (params == null) {
            throw new IllegalArgumentException("City parameters must not be null");
        }
        applySettings(params);
        seedField.setText(Long.toString(params.seed()));
    }

    void setDarkTheme(boolean darkTheme) {
        this.darkTheme = darkTheme;
        errorLabel.setForeground(darkTheme
                ? new java.awt.Color(255, 135, 135)
                : new java.awt.Color(180, 0, 0));
        mapWarningLabel.setForeground(darkTheme
                ? new java.awt.Color(255, 195, 100)
                : new java.awt.Color(160, 90, 0));
        streetWarningLabel.setForeground(darkTheme
                ? new java.awt.Color(255, 195, 100)
                : new java.awt.Color(160, 90, 0));
    }

    private void buildPanel() {
        setLayout(new BorderLayout(6, 6));
        setPreferredSize(new Dimension(380, 700));

        JPanel groups = new JPanel();
        groups.setLayout(new javax.swing.BoxLayout(groups, javax.swing.BoxLayout.Y_AXIS));
        groups.add(mapGroup());
        groups.add(blocksGroup());
        groups.add(streetsGroup());
        groups.add(heightsGroup());
        groups.add(randomGroup());

        JScrollPane scrollPane = new JScrollPane(groups);
        scrollPane.setBorder(BorderFactory.createEmptyBorder());
        add(scrollPane, BorderLayout.CENTER);
        add(actionPanel(), BorderLayout.SOUTH);
    }

    private JPanel mapGroup() {
        JPanel group = group("Map");
        int row = 0;
        row = addRow(group, row, "Width (m)", register(widthField));
        row = addRow(group, row, "Height (m)", register(heightField));
        row = addRow(group, row, "Cell size (m)", register(cellSizeField));
        row = addNote(group, row, dimensionsLabel);
        addNote(group, row, mapWarningLabel);
        return group;
    }

    private JPanel blocksGroup() {
        JPanel group = group("Blocks");
        int row = 0;
        row = addRow(group, row, "Count", register(blockCountField));
        row = addRow(group, row, "Seed style", register(seedStyleBox,
                "How block centres are placed."));
        row = addRow(group, row, jitterLabel, register(jitterField));
        row = addRow(group, row, lloydIterationsLabel, register(lloydIterationsField));
        row = addRow(group, row, "Empty fraction", register(emptyFractionField));
        register(borderStreetBox, "Draw a street along the map boundary.");
        GridBagConstraints checkboxConstraints = constraints(0, row);
        checkboxConstraints.gridwidth = 2;
        group.add(borderStreetBox, checkboxConstraints);
        return group;
    }

    private JPanel streetsGroup() {
        JPanel group = group("Streets");
        int row = addRow(group, 0, "Width (m)", register(streetWidthField));
        row = addNote(group, row, streetCellsLabel);
        addNote(group, row, streetWarningLabel);
        return group;
    }

    private JPanel heightsGroup() {
        JPanel group = group("Heights");
        int row = 0;
        row = addRow(group, row, "Mode", register(heightModeBox,
                "Height distribution used for buildings."));
        row = addRow(group, row, "Base (m)", register(baseHeightField));
        row = addRow(group, row, centerBoostLabel, register(centerBoostField));
        row = addRow(group, row, noiseSigmaLabel, register(noiseSigmaField));
        row = addRow(group, row, "Floor height (m)", register(floorHeightField));
        addRow(group, row, "Maximum (m)", register(maxHeightField));
        return group;
    }

    private JPanel randomGroup() {
        JPanel group = group("Random");
        JButton newSeedButton = new JButton("New seed");
        newSeedButton.setToolTipText("Roll a new random 64-bit seed.");
        inputs.add(newSeedButton);
        newSeedButton.addActionListener(event ->
                seedField.setText(Long.toString(ThreadLocalRandom.current().nextLong())));
        JPanel seedControls = new JPanel(new BorderLayout(4, 0));
        seedControls.add(register(seedField), BorderLayout.CENTER);
        seedControls.add(newSeedButton, BorderLayout.EAST);
        addRow(group, 0, "Seed", seedControls);
        return group;
    }

    private JPanel actionPanel() {
        JPanel buttons = new JPanel(new GridLayout(0, 2, 4, 4));
        generateButton.setToolTipText("Generate the city in the background.");
        resetButton.setToolTipText("Restore the default generator settings.");
        generateButton.addActionListener(event -> generateCity());
        resetButton.addActionListener(event -> resetSettings());
        buttons.add(generateButton);
        buttons.add(resetButton);
        addPresetButton(buttons, "Old town", cityParams(
                800, 800, 2, 64, 7, SeedStyle.RANDOM, 0.2, 0, 0.16, true,
                HeightMode.CITY_CENTER_FALLOFF, 6, 10, 2, 3, 36));
        addPresetButton(buttons, "Planned district", cityParams(
                1200, 900, 2, 90, 12, SeedStyle.JITTERED_GRID, 0.08, 0, 0.04, true,
                HeightMode.CONSTANT, 12, 0, 0, 3, 36));
        addPresetButton(buttons, "Downtown high-rise", cityParams(
                1000, 1000, 1.5, 100, 9, SeedStyle.RELAXED, 0.2, 3, 0.12, true,
                HeightMode.CITY_CENTER_FALLOFF, 12, 48, 6, 3, 150));

        JPanel footer = new JPanel(new BorderLayout(0, 4));
        footer.add(buttons, BorderLayout.NORTH);
        errorLabel.setForeground(new java.awt.Color(180, 0, 0));
        errorLabel.setToolTipText("Input validation and generation errors appear here.");
        footer.add(errorLabel, BorderLayout.SOUTH);
        add(footer, BorderLayout.SOUTH);
        return footer;
    }

    private void addPresetButton(JPanel buttons, String name, CityParams params) {
        JButton button = new JButton(name);
        button.setToolTipText("Load the " + name.toLowerCase(Locale.ROOT) + " preset.");
        inputs.add(button);
        button.addActionListener(event -> applySettings(params));
        buttons.add(button);
    }

    private static CityParams cityParams(double width, double height, double cellSize,
            int blocks, double streetWidth, SeedStyle seedStyle, double jitter, int lloydIterations,
            double emptyFraction, boolean borderStreet, HeightMode heightMode,
            double baseHeight, double centerBoost, double noiseSigma,
            double floorHeight, double maxHeight) {
        return new CityParams(width, height, cellSize, blocks, streetWidth, 0,
                seedStyle, jitter, lloydIterations, emptyFraction, borderStreet,
                heightMode, baseHeight, centerBoost, noiseSigma, floorHeight, maxHeight);
    }

    private static CityParams defaultParams() {
        return cityParams(150, 150, 1, 40, 2, SeedStyle.JITTERED_GRID,
                0.25, 0, 0.1, true, HeightMode.CITY_CENTER_FALLOFF,
                6, 24, 2, 3, 60);
    }

    private void applySettings(CityParams params) {
        widthField.setText(Double.toString(params.widthMetres()));
        heightField.setText(Double.toString(params.heightMetres()));
        cellSizeField.setText(Double.toString(params.cellSize()));
        blockCountField.setText(Integer.toString(params.numBlocks()));
        streetWidthField.setText(Double.toString(params.streetWidth()));
        seedStyleBox.setSelectedItem(params.seedStyle());
        jitterField.setText(Double.toString(params.jitter()));
        lloydIterationsField.setText(Integer.toString(params.lloydIterations()));
        emptyFractionField.setText(Double.toString(params.emptyFraction()));
        borderStreetBox.setSelected(params.borderStreet());
        heightModeBox.setSelectedItem(params.mode());
        baseHeightField.setText(Double.toString(params.baseHeight()));
        centerBoostField.setText(Double.toString(params.centerBoost()));
        noiseSigmaField.setText(Double.toString(params.noiseSigma()));
        floorHeightField.setText(Double.toString(params.floorHeight()));
        maxHeightField.setText(Double.toString(params.maxHeight()));
        errorLabel.setText(" ");
        updatePreview();
    }

    private void updateBlockParameterVisibility() {
        SeedStyle seedStyle = (SeedStyle) seedStyleBox.getSelectedItem();
        jitterLabel.setVisible(seedStyle == SeedStyle.JITTERED_GRID);
        jitterField.setVisible(seedStyle == SeedStyle.JITTERED_GRID);
        lloydIterationsLabel.setVisible(seedStyle == SeedStyle.RELAXED);
        lloydIterationsField.setVisible(seedStyle == SeedStyle.RELAXED);
        jitterField.getParent().revalidate();
        jitterField.getParent().repaint();
    }

    private void updateHeightParameterVisibility() {
        boolean usesCenterFalloff = heightModeBox.getSelectedItem() == HeightMode.CITY_CENTER_FALLOFF;
        centerBoostLabel.setVisible(usesCenterFalloff);
        centerBoostField.setVisible(usesCenterFalloff);
        noiseSigmaLabel.setVisible(usesCenterFalloff);
        noiseSigmaField.setVisible(usesCenterFalloff);
        heightModeBox.getParent().revalidate();
        heightModeBox.getParent().repaint();
    }

    private void resetSettings() {
        applySettings(defaultParams());
        seedField.setText("1");
    }

    private void generateCity() {
        if (worker != null && !worker.isDone()) {
            return;
        }
        if (project == null || rasterView == null) {
            showError("Generator panel is not bound to a project and raster view.");
            return;
        }

        CityParams params;
        try {
            params = readParams();
        } catch (IllegalArgumentException exception) {
            showError(exception.getMessage());
            return;
        }

        errorLabel.setText(" ");
        setInputsEnabled(false);
        progressConsumer.accept(0, 0);
        worker = new SwingWorker<>() {
            @Override
            protected Raster doInBackground() {
                ProgressListener listener = (completed, total) ->
                        publish(new ProgressUpdate(completed, total));
                return CityGenerator.generate(params, listener);
            }

            @Override
            protected void process(List<ProgressUpdate> updates) {
                if (!updates.isEmpty()) {
                    ProgressUpdate latest = updates.get(updates.size() - 1);
                    progressConsumer.accept(latest.completed(), latest.total());
                }
            }

            @Override
            protected void done() {
                try {
                    Raster generated = get();
                    project.addLayer("city", generated);
                    project.setCityParams(params);
                    rasterView.setRaster(generated);
                    rasterView.fitToView();
                    cityGenerated.accept(generated);
                    errorLabel.setText(" ");
                    progressConsumer.accept(generated.nRows, generated.nRows);
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    showError("City generation was interrupted.");
                } catch (ExecutionException exception) {
                    showError(errorMessage(exception.getCause()));
                } finally {
                    worker = null;
                    setInputsEnabled(true);
                }
            }
        };
        worker.execute();
    }

    private CityParams readParams() {
        double width = parseDouble(widthField, "Width");
        double height = parseDouble(heightField, "Height");
        double cellSize = parseDouble(cellSizeField, "Cell size");
        int blocks = parseInt(blockCountField, "Block count");
        double streetWidth = parseDouble(streetWidthField, "Street width");
        SeedStyle seedStyle = (SeedStyle) seedStyleBox.getSelectedItem();
        double jitter = parseDouble(jitterField, "Jitter");
        int iterations = parseInt(lloydIterationsField, "Lloyd iterations");
        double emptyFraction = parseDouble(emptyFractionField, "Empty fraction");
        HeightMode heightMode = (HeightMode) heightModeBox.getSelectedItem();
        long seed = parseLong(seedField, "Seed");
        double baseHeight = parseDouble(baseHeightField, "Base height");
        double centerBoost = parseDouble(centerBoostField, "Centre boost");
        double noiseSigma = parseDouble(noiseSigmaField, "Noise sigma");
        double floorHeight = parseDouble(floorHeightField, "Floor height");
        double maxHeight = parseDouble(maxHeightField, "Maximum height");

        CityParams params = new CityParams(width, height, cellSize, blocks, streetWidth,
                seed, seedStyle, jitter, iterations, emptyFraction, borderStreetBox.isSelected(),
                heightMode, baseHeight, centerBoost, noiseSigma, floorHeight, maxHeight);
        validateRasterSize(params);
        return params;
    }

    private static void validateRasterSize(CityParams params) {
        double columns = Math.ceil(params.widthMetres() / params.cellSize());
        double rows = Math.ceil(params.heightMetres() / params.cellSize());
        if (!Double.isFinite(columns) || !Double.isFinite(rows)
                || columns < 1 || rows < 1
                || columns > Integer.MAX_VALUE || rows > Integer.MAX_VALUE) {
            throw new IllegalArgumentException("Map dimensions and cell size produce unsupported raster dimensions");
        }
        if (columns * rows > Integer.MAX_VALUE) {
            throw new IllegalArgumentException("Raster has too many cells");
        }
        if (params.numBlocks() > columns * rows) {
            throw new IllegalArgumentException("Block count cannot exceed the number of raster cells");
        }
    }

    private void updatePreview() {
        Double width = previewNumber(widthField);
        Double height = previewNumber(heightField);
        Double cellSize = previewNumber(cellSizeField);
        if (!positiveFinite(width) || !positiveFinite(height) || !positiveFinite(cellSize)) {
            dimensionsLabel.setText("Raster: enter positive dimensions and cell size");
            mapWarningLabel.setText(" ");
        } else {
            double columns = Math.ceil(width / cellSize);
            double rows = Math.ceil(height / cellSize);
            if (!Double.isFinite(columns) || !Double.isFinite(rows)
                    || columns > Integer.MAX_VALUE || rows > Integer.MAX_VALUE) {
                dimensionsLabel.setText("Raster: dimensions exceed generator limits");
                mapWarningLabel.setText(" ");
            } else {
                dimensionsLabel.setText(String.format(Locale.ROOT, "Raster: %.0f x %.0f cells",
                        columns, rows));
                mapWarningLabel.setText(columns * rows > LARGE_RASTER_CELLS
                        ? "Large raster (>4 million cells) may take a while."
                        : " ");
            }
        }

        Double streetWidth = previewNumber(streetWidthField);
        if (positiveFinite(cellSize) && streetWidth != null && Double.isFinite(streetWidth)
                && streetWidth >= 0) {
            double cells = streetWidth / cellSize;
            streetCellsLabel.setText(String.format(Locale.ROOT, "Street width: %.2f cells", cells));
            streetWarningLabel.setText(cells < 2
                    ? "Narrower than 2 cells; streets may be hard to represent."
                    : " ");
        } else {
            streetCellsLabel.setText("Street width: —");
            streetWarningLabel.setText(" ");
        }
    }

    private static Double previewNumber(JTextField field) {
        try {
            return Double.parseDouble(field.getText().trim());
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    private static boolean positiveFinite(Double value) {
        return value != null && Double.isFinite(value) && value > 0;
    }

    private static JTextField field(String value, String name, String tooltip) {
        JTextField field = new JTextField(value, 9);
        field.setName(name);
        field.setToolTipText(tooltip);
        return field;
    }

    private JTextField register(JTextField field) {
        inputs.add(field);
        field.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent event) {
                inputChanged();
            }

            @Override
            public void removeUpdate(DocumentEvent event) {
                inputChanged();
            }

            @Override
            public void changedUpdate(DocumentEvent event) {
                inputChanged();
            }
        });
        return field;
    }

    private <T extends JComponent> T register(T component, String tooltip) {
        inputs.add(component);
        component.setToolTipText(tooltip);
        return component;
    }

    private void inputChanged() {
        if (!errorLabel.getText().isBlank()) {
            errorLabel.setText(" ");
        }
        updatePreview();
    }

    private void setInputsEnabled(boolean enabled) {
        for (JComponent input : inputs) {
            input.setEnabled(enabled);
        }
        generateButton.setEnabled(enabled);
        resetButton.setEnabled(enabled);
    }

    private void showError(String message) {
        errorLabel.setForeground(darkTheme
                ? new java.awt.Color(255, 135, 135)
                : new java.awt.Color(180, 0, 0));
        errorLabel.setText(message == null || message.isBlank() ? "City generation failed." : message);
    }

    private static String errorMessage(Throwable cause) {
        if (cause == null || cause.getMessage() == null || cause.getMessage().isBlank()) {
            return cause == null ? "City generation failed." : cause.getClass().getSimpleName();
        }
        return cause.getMessage();
    }

    private static double parseDouble(JTextField field, String label) {
        try {
            return Double.parseDouble(field.getText().trim());
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException(label + " must be a number.", exception);
        }
    }

    private static int parseInt(JTextField field, String label) {
        try {
            return Integer.parseInt(field.getText().trim());
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException(label + " must be a whole number.", exception);
        }
    }

    private static long parseLong(JTextField field, String label) {
        try {
            return Long.parseLong(field.getText().trim());
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException(label + " must be a whole number.", exception);
        }
    }

    private static JPanel group(String title) {
        JPanel panel = new JPanel(new GridBagLayout());
        panel.setBorder(BorderFactory.createTitledBorder(title));
        panel.setAlignmentX(Component.LEFT_ALIGNMENT);
        return panel;
    }

    private static int addRow(JPanel panel, int row, String label, JComponent component) {
        return addRow(panel, row, new JLabel(label), component);
    }

    private static int addRow(JPanel panel, int row, JLabel label, JComponent component) {
        JLabel labelComponent = label;
        labelComponent.setToolTipText(component.getToolTipText());
        GridBagConstraints labelConstraints = constraints(0, row);
        panel.add(labelComponent, labelConstraints);

        GridBagConstraints inputConstraints = constraints(1, row);
        inputConstraints.weightx = 1;
        inputConstraints.fill = GridBagConstraints.HORIZONTAL;
        panel.add(component, inputConstraints);
        return row + 1;
    }

    private static int addNote(JPanel panel, int row, JLabel label) {
        GridBagConstraints noteConstraints = constraints(0, row);
        noteConstraints.gridwidth = 2;
        noteConstraints.fill = GridBagConstraints.HORIZONTAL;
        panel.add(label, noteConstraints);
        return row + 1;
    }

    private static GridBagConstraints constraints(int column, int row) {
        GridBagConstraints constraints = new GridBagConstraints();
        constraints.gridx = column;
        constraints.gridy = row;
        constraints.insets = new Insets(3, 5, 3, 5);
        constraints.anchor = GridBagConstraints.WEST;
        return constraints;
    }

    private record ProgressUpdate(int completed, int total) {
    }
}
