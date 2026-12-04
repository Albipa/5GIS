package kth.gis5g.ui;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.prefs.Preferences;

import javax.imageio.ImageIO;
import javax.swing.BorderFactory;
import javax.swing.JCheckBox;
import javax.swing.JCheckBoxMenuItem;
import javax.swing.JComponent;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JMenu;
import javax.swing.JMenuBar;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.JRadioButton;
import javax.swing.JSplitPane;
import javax.swing.JTabbedPane;
import javax.swing.JTextField;
import javax.swing.JScrollPane;
import javax.swing.JViewport;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.text.JTextComponent;
import javax.swing.border.TitledBorder;

import kth.gis5g.generator.Raster;
import kth.gis5g.io.CityFileService;
import kth.gis5g.io.CityFileService.CityDocument;
import kth.gis5g.project.Project;
import kth.gis5g.view.RasterView;
import se.kth.ag2411.mapalgebra.Layer;
import signalplanner.SpotFindPanel;

public final class MainFrame extends JFrame {
    private static final long serialVersionUID = 1L;
    private static final Color DARK_BACKGROUND = new Color(38, 40, 44);
    private static final Color DARK_PANEL = new Color(49, 52, 58);
    private static final Color DARK_INPUT = new Color(60, 63, 69);
    private static final Color DARK_FOREGROUND = new Color(232, 234, 237);
    private static final int MAX_RECENT_FILES = 8;
    private static final String RECENT_FILE_KEY = "recentFile.";

    private final Project project = new Project();
    private final RasterView rasterView = new RasterView();
    private final JTabbedPane toolTabs = new JTabbedPane(JTabbedPane.LEFT);
    private final SpotFindPanel spotFindPanel = new SpotFindPanel();
    private final JPanel statusBar = new JPanel(new BorderLayout(10, 0));
    private final JLabel statusLabel = new JLabel("Ready");
    private final JProgressBar progressBar = new JProgressBar(0, 100);
    private final JMenuItem exportImageItem = new JMenuItem("Export Image...");
    private final JMenu recentFilesMenu = new JMenu("Recent Files");
    private final Preferences preferences = Preferences.userNodeForPackage(MainFrame.class);
    private final GeneratorPanel generatorPanel;
    private boolean darkTheme;

    public MainFrame() {
        super("5GIS");
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);

        generatorPanel = new GeneratorPanel(this::updateProgress, spotFindPanel::setCityRaster);
        toolTabs.addChangeListener(event -> updateToolView());
        addToolPanel(generatorPanel);
        toolTabs.addTab("SpotFind", spotFindPanel);
        configureRasterView();
        configureWindow();
        setJMenuBar(createMenuBar());
        applyTheme(false);
    }

    public Project getProject() {
        return project;
    }

    public RasterView getRasterView() {
        return rasterView;
    }

    public void selectSpotFind() {
        toolTabs.setSelectedComponent(spotFindPanel);
    }

    public void addToolPanel(ToolPanel toolPanel) {
        if (toolPanel == null) {
            throw new IllegalArgumentException("Tool panel must not be null");
        }
        String name = toolPanel.getName();
        JComponent component = toolPanel.getComponent();
        if (name == null || name.isBlank() || component == null) {
            throw new IllegalArgumentException("Tool panel must have a name and component");
        }
        toolPanel.bind(project, rasterView);
        JSplitPane splitPane = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, component, null);
        splitPane.setDividerLocation(280);
        splitPane.setContinuousLayout(true);
        toolTabs.addTab(name, splitPane);
    }

    private void updateToolView() {
        Component selected = toolTabs.getSelectedComponent();
        if (selected instanceof JSplitPane splitPane && splitPane.getRightComponent() != rasterView) {
            int dividerLocation = splitPane.getDividerLocation();
            splitPane.setRightComponent(rasterView);
            splitPane.setDividerLocation(dividerLocation);
        }
        boolean usesCityView = selected instanceof JSplitPane;
        statusBar.setVisible(usesCityView);
        exportImageItem.setEnabled(usesCityView);
        updateTabColors();
    }

    private void updateTabColors() {
        // The native look and feel draws its own selected-tab background.
        for (int index = 0; index < toolTabs.getTabCount(); index++) {
            Color foreground = darkTheme && index != toolTabs.getSelectedIndex()
                    ? DARK_FOREGROUND : UIManager.getColor("TabbedPane.foreground");
            toolTabs.setForegroundAt(index, foreground);
        }
    }

    private void configureWindow() {
        statusBar.setBorder(BorderFactory.createEmptyBorder(4, 8, 4, 8));
        progressBar.setStringPainted(true);
        progressBar.setString("Idle");
        progressBar.setPreferredSize(new Dimension(220, 20));
        statusBar.add(statusLabel, BorderLayout.CENTER);
        statusBar.add(progressBar, BorderLayout.EAST);

        setLayout(new BorderLayout());
        add(toolTabs, BorderLayout.CENTER);
        add(statusBar, BorderLayout.SOUTH);
        setMinimumSize(new Dimension(1000, 700));
        setSize(1360, 900);
        setLocationRelativeTo(null);
    }

    private void configureRasterView() {
        rasterView.setCellHoverListener((row, col, x, y, value) ->
                statusLabel.setText(String.format(Locale.ROOT,
                        "row %d, col %d | x %.1f m, y %.1f m | %.2f m",
                        row, col, x, y, value)));
        rasterView.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseExited(MouseEvent event) {
                statusLabel.setText("Ready");
            }
        });
    }

    private JMenuBar createMenuBar() {
        JMenuBar menuBar = new JMenuBar();

        JMenu fileMenu = new JMenu("File");
        JMenuItem saveCityItem = new JMenuItem("Save City...");
        saveCityItem.addActionListener(event -> chooseSaveCity());
        JMenuItem openCityItem = new JMenuItem("Open City...");
        openCityItem.addActionListener(event -> chooseOpenCity());
        exportImageItem.addActionListener(event -> chooseExportImage());
        JMenuItem exitItem = new JMenuItem("Exit");
        exitItem.addActionListener(event -> dispose());
        fileMenu.add(saveCityItem);
        fileMenu.add(openCityItem);
        fileMenu.add(exportImageItem);
        fileMenu.addSeparator();
        refreshRecentFiles();
        fileMenu.add(recentFilesMenu);
        fileMenu.addSeparator();
        fileMenu.add(exitItem);

        JMenu viewMenu = new JMenu("View");
        JCheckBoxMenuItem darkThemeItem = new JCheckBoxMenuItem("Dark theme");
        darkThemeItem.addActionListener(event -> applyTheme(darkThemeItem.isSelected()));
        viewMenu.add(darkThemeItem);

        JMenu helpMenu = new JMenu("Help");
        JMenuItem aboutItem = new JMenuItem("About");
        aboutItem.addActionListener(event -> JOptionPane.showMessageDialog(this,
                "5GIS\nGenerate raster-based cities and plan signal coverage with SpotFind.",
                "About 5GIS", JOptionPane.INFORMATION_MESSAGE));
        helpMenu.add(aboutItem);

        menuBar.add(fileMenu);
        menuBar.add(viewMenu);
        menuBar.add(helpMenu);
        return menuBar;
    }

    private void chooseSaveCity() {
        if (project.getLayer("city") == null) {
            showFileError("There is no city layer to save.");
            return;
        }
        JFileChooser chooser = cityChooser("Save City", "ASCII grid (*.asc)", "asc");
        chooser.setSelectedFile(new File("city.asc"));
        if (chooser.showSaveDialog(this) == JFileChooser.APPROVE_OPTION) {
            saveCity(chooser.getSelectedFile().toPath());
        }
    }

    private void saveCity(Path selectedPath) {
        Layer layer = project.getLayer("city");
        if (layer == null) {
            showFileError("There is no city layer to save.");
            return;
        }
        try {
            CityFileService.saveCity(selectedPath, layer, project.getCityParams().orElse(null));
            Path savedPath = CityFileService.asciiPath(selectedPath);
            statusLabel.setText("Saved " + savedPath.getFileName());
        } catch (IOException | IllegalArgumentException | SecurityException exception) {
            showFileError(exception.getMessage());
            return;
        }
        try {
            addRecentFile(CityFileService.asciiPath(selectedPath));
        } catch (IllegalArgumentException | SecurityException exception) {
            showFileError("City saved, but the recent-files list could not be updated: "
                    + exception.getMessage());
        }
    }

    private void chooseOpenCity() {
        JFileChooser chooser = cityChooser("Open City", "ASCII grid (*.asc)", "asc");
        if (chooser.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
            openCity(chooser.getSelectedFile().toPath());
        }
    }

    private void openCity(Path selectedPath) {
        try {
            CityDocument document = CityFileService.loadCity(selectedPath);
            Raster raster = document.raster();
            project.addLayer("city", raster);
            project.setCityParams(document.cityParams());
            if (document.cityParams() != null) {
                generatorPanel.setParams(document.cityParams());
            }
            rasterView.setRaster(raster);
            rasterView.fitToView();
            spotFindPanel.setCityRaster(raster);
            Path openedPath = CityFileService.asciiPath(selectedPath);
            statusLabel.setText(document.cityParams() == null
                    ? "Opened " + openedPath.getFileName() + " (generation parameters unavailable)"
                    : "Opened " + openedPath.getFileName());
        } catch (IOException | IllegalArgumentException | SecurityException exception) {
            showFileError(exception.getMessage());
            return;
        }
        try {
            addRecentFile(CityFileService.asciiPath(selectedPath));
        } catch (IllegalArgumentException | SecurityException exception) {
            showFileError("City opened, but the recent-files list could not be updated: "
                    + exception.getMessage());
        }
    }

    private void chooseExportImage() {
        JFileChooser chooser = cityChooser("Export Image", "PNG image (*.png)", "png");
        chooser.setSelectedFile(new File("city.png"));
        if (chooser.showSaveDialog(this) == JFileChooser.APPROVE_OPTION) {
            exportImage(chooser.getSelectedFile().toPath());
        }
    }

    private void exportImage(Path selectedPath) {
        if (rasterView.getWidth() <= 0 || rasterView.getHeight() <= 0) {
            showFileError("The raster view has no drawable size.");
            return;
        }
        Path pngPath = pngPath(selectedPath);
        BufferedImage image = new BufferedImage(rasterView.getWidth(), rasterView.getHeight(),
                BufferedImage.TYPE_INT_ARGB);
        java.awt.Graphics2D graphics = image.createGraphics();
        try {
            rasterView.printAll(graphics);
        } finally {
            graphics.dispose();
        }
        try {
            if (!ImageIO.write(image, "png", pngPath.toFile())) {
                throw new IOException("No PNG image writer is available");
            }
            statusLabel.setText("Exported " + pngPath.getFileName());
        } catch (IOException | IllegalArgumentException | SecurityException exception) {
            showFileError(exception.getMessage());
        }
    }

    private JFileChooser cityChooser(String title, String filterName, String extension) {
        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle(title);
        chooser.setFileFilter(new FileNameExtensionFilter(filterName, extension));
        chooser.setAcceptAllFileFilterUsed(false);
        return chooser;
    }

    private void refreshRecentFiles() {
        recentFilesMenu.removeAll();
        int count = 0;
        for (int index = 0; index < MAX_RECENT_FILES; index++) {
            String savedPath = preferences.get(RECENT_FILE_KEY + index, null);
            if (savedPath == null) {
                continue;
            }
            Path path = Path.of(savedPath);
            String label = path.getFileName() == null ? savedPath : path.getFileName().toString();
            JMenuItem recentItem = new JMenuItem(label);
            recentItem.setToolTipText(savedPath);
            recentItem.addActionListener(event -> openCity(path));
            recentFilesMenu.add(recentItem);
            count++;
        }
        if (count == 0) {
            JMenuItem emptyItem = new JMenuItem("(No recent files)");
            emptyItem.setEnabled(false);
            recentFilesMenu.add(emptyItem);
        }
    }

    private void addRecentFile(Path path) {
        String recent = path.toAbsolutePath().normalize().toString();
        List<String> paths = new ArrayList<>();
        paths.add(recent);
        for (int index = 0; index < MAX_RECENT_FILES; index++) {
            String savedPath = preferences.get(RECENT_FILE_KEY + index, null);
            if (savedPath != null && !savedPath.equals(recent)) {
                paths.add(savedPath);
            }
        }
        for (int index = 0; index < MAX_RECENT_FILES; index++) {
            String key = RECENT_FILE_KEY + index;
            if (index < paths.size()) {
                preferences.put(key, paths.get(index));
            } else {
                preferences.remove(key);
            }
        }
        refreshRecentFiles();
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

    private void showFileError(String message) {
        JOptionPane.showMessageDialog(this,
                message == null || message.isBlank() ? "The file operation failed." : message,
                "File operation failed", JOptionPane.ERROR_MESSAGE);
    }

    private void updateProgress(int completed, int total) {
        if (total <= 0) {
            progressBar.setValue(0);
            progressBar.setString("Generating...");
            return;
        }
        int percentage = (int) Math.round(100.0 * completed / total);
        progressBar.setValue(Math.max(0, Math.min(100, percentage)));
        progressBar.setString(completed >= total
                ? "Complete"
                : String.format(Locale.ROOT, "Generating %d/%d rows", completed, total));
    }

    private void applyTheme(boolean dark) {
        darkTheme = dark;
        SwingUtilities.updateComponentTreeUI(this);
        styleComponent(getContentPane(), dark);
        styleComponent(getJMenuBar(), dark);
        updateTabColors();
        rasterView.setBackground(dark ? DARK_BACKGROUND : new Color(232, 232, 232));
        rasterView.setForeground(dark ? DARK_FOREGROUND : Color.DARK_GRAY);
        generatorPanel.setDarkTheme(dark);
        repaint();
    }

    private static void styleComponent(Component component, boolean dark) {
        if (component == null) {
            return;
        }
        Color background = dark ? DARK_PANEL : null;
        Color foreground = dark ? DARK_FOREGROUND : null;
        if (component instanceof JPanel || component instanceof JTabbedPane
                || component instanceof JSplitPane || component instanceof JScrollPane
                || component instanceof JViewport || component instanceof JMenuBar
                || component instanceof JMenu || component instanceof JMenuItem) {
            component.setBackground(dark ? background : javax.swing.UIManager.getColor(
                    component instanceof JMenuBar ? "MenuBar.background" : "Panel.background"));
        }
        if (component instanceof JTextComponent textComponent) {
            textComponent.setCaretColor(dark ? DARK_FOREGROUND
                    : javax.swing.UIManager.getColor("TextField.caretForeground"));
            textComponent.setSelectionColor(dark ? new Color(65, 105, 150)
                    : javax.swing.UIManager.getColor("TextField.selectionBackground"));
        }
        if (component instanceof JTextComponent || component instanceof JCheckBox
                || component instanceof JRadioButton
                || component instanceof JLabel || component instanceof JProgressBar
                || component instanceof JTabbedPane || component instanceof JMenuBar
                || component instanceof JMenu || component instanceof JMenuItem) {
            component.setForeground(dark ? foreground : javax.swing.UIManager.getColor(
                    component instanceof JLabel ? "Label.foreground" : "Button.foreground"));
        }
        if (component instanceof JTextField || component instanceof javax.swing.JComboBox<?>
                || component instanceof JCheckBox) {
            component.setBackground(dark ? DARK_INPUT : javax.swing.UIManager.getColor(
                    component instanceof JTextField ? "TextField.background" : "ComboBox.background"));
        }
        if (component instanceof JProgressBar progressBar) {
            progressBar.setBackground(dark ? DARK_INPUT : javax.swing.UIManager.getColor("ProgressBar.background"));
            progressBar.setForeground(dark ? new Color(95, 160, 220)
                    : javax.swing.UIManager.getColor("ProgressBar.foreground"));
        }
        if (component instanceof JComponent swingComponent
                && swingComponent.getBorder() instanceof TitledBorder titledBorder) {
            titledBorder.setTitleColor(dark ? foreground : javax.swing.UIManager.getColor("TitledBorder.titleColor"));
        }
        if (component instanceof Container container) {
            for (Component child : container.getComponents()) {
                styleComponent(child, dark);
            }
        }
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> new MainFrame().setVisible(true));
    }

}
