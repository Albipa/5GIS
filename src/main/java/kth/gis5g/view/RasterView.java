package kth.gis5g.view;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Polygon;
import java.awt.RenderingHints;
import java.awt.Toolkit;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;
import java.awt.event.MouseWheelListener;
import java.awt.geom.AffineTransform;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

import javax.swing.Timer;

import kth.gis5g.generator.Raster;
import se.kth.ag2411.mapalgebra.Layer;
import se.kth.ag2411.mapalgebra.MapPanel;

public final class RasterView extends MapPanel {
    private static final long serialVersionUID = 1L;
    private static final double MIN_ZOOM = 0.001;
    private static final double MAX_ZOOM = 64;

    private Raster raster;
    private ColorRamp colorRamp;
    private BufferedImage cityImage;
    private List<OverlayLayer> overlays = List.of();
    private List<BufferedImage> overlayImages = List.of();
    private List<MarkerPoint> markers = List.of();
    private List<RadiusCircle> radiusCircles = List.of();
    private CellClickListener cellClickListener;
    private CellHoverListener cellHoverListener;
    private boolean legendVisible = true;
    private double zoom;
    private double offsetX;
    private double offsetY;
    private Point dragStart;
    private double dragOffsetX;
    private double dragOffsetY;
    private Timer pendingClickTimer;
    private CellHit pendingClick;

    public RasterView() {
        super(new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB), 1);
        this.cityImage = image;
        setOpaque(true);
        setBackground(new Color(232, 232, 232));
        setPreferredSize(new Dimension(900, 700));
        installMouseHandlers();
    }

    public RasterView(Raster raster) {
        this(raster, ColorRamp.forRaster(requireRaster(raster)));
    }

    public RasterView(Raster raster, ColorRamp colorRamp) {
        this();
        if (colorRamp == null) {
            throw new IllegalArgumentException("Color ramp must not be null");
        }
        this.raster = requireRaster(raster);
        this.colorRamp = colorRamp;
        this.cityImage = colorRamp.render(raster);
        this.image = cityImage;
    }

    public void setRaster(Raster raster) {
        Raster checkedRaster = requireRaster(raster);
        ColorRamp ramp = ColorRamp.forRaster(checkedRaster);
        setRaster(checkedRaster, ramp, ramp.render(checkedRaster));
    }

    public void setRaster(Raster raster, BufferedImage displayImage) {
        Raster checkedRaster = requireRaster(raster);
        if (displayImage == null) {
            throw new IllegalArgumentException("Display image must not be null");
        }
        setRaster(checkedRaster, null, displayImage);
    }

    private void setRaster(Raster raster, ColorRamp ramp, BufferedImage displayImage) {
        cancelPendingClick();
        if (displayImage.getWidth() <= 0 || displayImage.getHeight() <= 0) {
            throw new IllegalArgumentException("Display image must have positive dimensions");
        }
        this.raster = raster;
        this.colorRamp = ramp;
        this.cityImage = displayImage;
        this.image = cityImage;
        this.overlays = List.of();
        this.overlayImages = List.of();
        this.markers = List.of();
        this.radiusCircles = List.of();
        this.zoom = 0;
        repaint();
    }

    public Raster getRaster() {
        return raster;
    }

    public void setDisplayImage(BufferedImage image) {
        if (image == null) {
            throw new IllegalArgumentException("Display image must not be null");
        }
        if (raster == null) {
            throw new IllegalStateException("A city raster is required before setting a display image");
        }
        if (image.getWidth() <= 0 || image.getHeight() <= 0) {
            throw new IllegalArgumentException("Display image must have positive dimensions");
        }
        cityImage = image;
        this.image = image;
        repaint();
    }

    public void setLegendVisible(boolean visible) {
        legendVisible = visible;
        repaint();
    }

    public void setColorRamp(ColorRamp colorRamp) {
        if (colorRamp == null) {
            throw new IllegalArgumentException("Color ramp must not be null");
        }
        if (raster == null) {
            throw new IllegalStateException("A city raster is required before setting its color ramp");
        }
        this.colorRamp = colorRamp;
        this.cityImage = colorRamp.render(raster);
        this.image = cityImage;
        repaint();
    }

    public void setOverlays(List<OverlayLayer> overlays) {
        if (overlays == null) {
            throw new IllegalArgumentException("Overlay list must not be null");
        }
        if (raster == null) {
            throw new IllegalStateException("A city raster is required before setting overlays");
        }
        List<OverlayLayer> checked = new ArrayList<>(overlays.size());
        List<BufferedImage> rendered = new ArrayList<>(overlays.size());
        for (OverlayLayer overlay : overlays) {
            if (overlay == null) {
                throw new IllegalArgumentException("Overlay list must not contain null entries");
            }
            validateAlignment(overlay.layer(), raster);
            checked.add(overlay);
            rendered.add(renderOverlay(overlay, raster));
        }
        this.overlays = List.copyOf(checked);
        this.overlayImages = List.copyOf(rendered);
        repaint();
    }

    public List<OverlayLayer> getOverlays() {
        return overlays;
    }

    public void setMarkers(List<MarkerPoint> markers) {
        if (markers == null) {
            throw new IllegalArgumentException("Marker list must not be null");
        }
        if (raster == null) {
            throw new IllegalStateException("A city raster is required before setting markers");
        }
        for (MarkerPoint marker : markers) {
            if (marker == null || marker.row() >= raster.nRows || marker.col() >= raster.nCols) {
                throw new IllegalArgumentException("Markers must be non-null and within the raster");
            }
        }
        this.markers = List.copyOf(markers);
        repaint();
    }

    public void setRadiusCircles(List<RadiusCircle> radiusCircles) {
        if (radiusCircles == null) {
            throw new IllegalArgumentException("Radius circle list must not be null");
        }
        if (raster == null) {
            throw new IllegalStateException("A city raster is required before setting radius circles");
        }
        for (RadiusCircle circle : radiusCircles) {
            if (circle == null || circle.row() >= raster.nRows || circle.col() >= raster.nCols) {
                throw new IllegalArgumentException("Radius circles must be non-null and within the raster");
            }
        }
        this.radiusCircles = List.copyOf(radiusCircles);
        repaint();
    }

    public void setCellClickListener(CellClickListener listener) {
        this.cellClickListener = listener;
    }

    public void setCellHoverListener(CellHoverListener listener) {
        this.cellHoverListener = listener;
    }

    public void fitToView() {
        if (raster == null) {
            return;
        }
        int width = getWidth();
        int height = getHeight();
        if (width <= 0 || height <= 0) {
            return;
        }
        double availableWidth = Math.max(1, width - 36);
        double availableHeight = Math.max(1, height - 36);
        zoom = Math.max(MIN_ZOOM, Math.min(MAX_ZOOM,
                Math.min(availableWidth / raster.nCols, availableHeight / raster.nRows)));
        offsetX = (width - raster.nCols * zoom) / 2;
        offsetY = (height - raster.nRows * zoom) / 2;
        repaint();
    }

    @Override
    protected void drawMap(Graphics graphics) {
        if (raster == null) {
            graphics.setColor(getForeground());
            String message = "Generate a city to begin";
            int x = Math.max(12, (getWidth() - graphics.getFontMetrics().stringWidth(message)) / 2);
            int y = Math.max(graphics.getFontMetrics().getAscent(),
                    (getHeight() + graphics.getFontMetrics().getAscent()) / 2);
            graphics.drawString(message, x, y);
            return;
        }
        if (zoom == 0) {
            fitToView();
        }
        Graphics2D g = (Graphics2D) graphics.create();
        try {
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                    RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                    RenderingHints.VALUE_ANTIALIAS_ON);
            drawImage(g, cityImage);
            for (BufferedImage overlay : overlayImages) {
                drawImage(g, overlay);
            }
            drawRadiusCircles(g);
            drawMarkers(g);
            if (legendVisible) {
                if (colorRamp == null) {
                    colorRamp = ColorRamp.forRaster(raster);
                }
                drawLegend(g);
            }
            drawScaleBar(g);
            drawNorthArrow(g);
        } finally {
            g.dispose();
        }
    }

    private void installMouseHandlers() {
        MouseAdapter mouse = new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent event) {
                if (event.getButton() == MouseEvent.BUTTON1) {
                    dragStart = new Point(event.getX(), event.getY());
                    dragOffsetX = offsetX;
                    dragOffsetY = offsetY;
                }
            }

            @Override
            public void mouseDragged(MouseEvent event) {
                if (dragStart == null) {
                    return;
                }
                if (Math.abs(event.getX() - dragStart.x) + Math.abs(event.getY() - dragStart.y) > 2) {
                    setCursor(Cursor.getPredefinedCursor(Cursor.MOVE_CURSOR));
                }
                offsetX = dragOffsetX + event.getX() - dragStart.x;
                offsetY = dragOffsetY + event.getY() - dragStart.y;
                repaint();
            }

            @Override
            public void mouseReleased(MouseEvent event) {
                dragStart = null;
                setCursor(Cursor.getDefaultCursor());
            }

            @Override
            public void mouseClicked(MouseEvent event) {
                if (event.getButton() != MouseEvent.BUTTON1) {
                    return;
                }
                if (event.getClickCount() >= 2) {
                    cancelPendingClick();
                    fitToView();
                } else {
                    scheduleCellClick(event.getX(), event.getY());
                }
            }

            @Override
            public void mouseMoved(MouseEvent event) {
                reportHover(event.getX(), event.getY());
            }
        };
        addMouseListener(mouse);
        addMouseMotionListener(mouse);
        addMouseWheelListener(new WheelZoomHandler());
    }

    private void scheduleCellClick(int x, int y) {
        cancelPendingClick();
        CellHit hit = cellAt(x, y);
        if (hit == null || cellClickListener == null) {
            return;
        }
        pendingClick = hit;
        pendingClickTimer = new Timer(doubleClickInterval(), event -> {
            CellHit click = pendingClick;
            pendingClick = null;
            pendingClickTimer = null;
            if (click != null && cellClickListener != null) {
                cellClickListener.onCellClick(click.row, click.col);
            }
        });
        pendingClickTimer.setRepeats(false);
        pendingClickTimer.start();
    }

    private void cancelPendingClick() {
        if (pendingClickTimer != null) {
            pendingClickTimer.stop();
            pendingClickTimer = null;
        }
        pendingClick = null;
    }

    private void reportHover(int x, int y) {
        CellHit hit = cellAt(x, y);
        if (hit == null) {
            setToolTipText(null);
            return;
        }
        setToolTipText(String.format(Locale.ROOT,
                "row %d, col %d | x %.1f m, y %.1f m | %.2f m",
                hit.row, hit.col, hit.x, hit.y, hit.value));
        if (cellHoverListener != null) {
            cellHoverListener.onCellHover(hit.row, hit.col, hit.x, hit.y, hit.value);
        }
    }

    private CellHit cellAt(int screenX, int screenY) {
        if (raster == null || zoom <= 0) {
            return null;
        }
        int col = (int) Math.floor((screenX - offsetX) / zoom);
        int row = (int) Math.floor((screenY - offsetY) / zoom);
        if (row < 0 || row >= raster.nRows || col < 0 || col >= raster.nCols) {
            return null;
        }
        double x = raster.origin[0] + cellCenter(col, raster.widthMetres, raster.resolution);
        double y = raster.origin[1] + raster.heightMetres
                - cellCenter(row, raster.heightMetres, raster.resolution);
        return new CellHit(row, col, x, y, raster.values[row][col]);
    }

    private void drawImage(Graphics2D g, BufferedImage image) {
        AffineTransform transform = new AffineTransform();
        transform.translate(offsetX, offsetY);
        transform.scale(raster.nCols * zoom / image.getWidth(),
                raster.nRows * zoom / image.getHeight());
        g.drawImage(image, transform, this);
    }

    private void drawMarkers(Graphics2D g) {
        for (MarkerPoint marker : markers) {
            int x = (int) Math.round(offsetX + (marker.col() + 0.5) * zoom);
            int y = (int) Math.round(offsetY + (marker.row() + 0.5) * zoom);
            g.setColor(Color.BLACK);
            g.fillOval(x - 7, y - 7, 14, 14);
            g.setColor(marker.color());
            g.fillOval(x - 5, y - 5, 10, 10);
            if (!marker.label().isEmpty()) {
                g.setColor(Color.BLACK);
                g.drawString(marker.label(), x + 8, y - 6);
            }
        }
    }

    private void drawRadiusCircles(Graphics2D g) {
        Graphics2D clipped = (Graphics2D) g.create();
        try {
            clipped.clip(new Rectangle2D.Double(
                    offsetX, offsetY, raster.nCols * zoom, raster.nRows * zoom));
            for (RadiusCircle circle : radiusCircles) {
                int x = (int) Math.round(offsetX + (circle.col() + 0.5) * zoom);
                int y = (int) Math.round(offsetY + (circle.row() + 0.5) * zoom);
                double radiusPixels = circle.radiusMetres() / raster.resolution * zoom;
                Ellipse2D outline = new Ellipse2D.Double(
                        x - radiusPixels, y - radiusPixels, radiusPixels * 2, radiusPixels * 2);
                clipped.setStroke(new BasicStroke(3));
                clipped.setColor(Color.WHITE);
                clipped.draw(outline);
                clipped.setStroke(new BasicStroke(1));
                clipped.setColor(circle.color());
                clipped.draw(outline);
            }
        } finally {
            clipped.dispose();
        }
    }

    private void drawLegend(Graphics2D g) {
        int x = 12;
        int y = 12;
        int width = 186;
        int height = 82;
        g.setColor(new Color(255, 255, 255, 225));
        g.fillRoundRect(x, y, width, height, 8, 8);
        g.setColor(new Color(55, 55, 55));
        g.drawRoundRect(x, y, width, height, 8, 8);
        g.drawString("0 = street", x + 10, y + 19);
        g.setColor(colorRamp.streetColor());
        g.fillRect(x + 112, y + 8, 20, 14);
        g.setColor(Color.DARK_GRAY);
        g.drawRect(x + 112, y + 8, 20, 14);
        g.drawString("Height (m)", x + 10, y + 41);
        int rampX = x + 76;
        int rampY = y + 30;
        int rampWidth = 100;
        for (int i = 0; i < rampWidth; i++) {
            g.setColor(colorRamp.colorAt((double) i / (rampWidth - 1)));
            g.drawLine(rampX + i, rampY, rampX + i, rampY + 12);
        }
        g.setColor(Color.DARK_GRAY);
        if (colorRamp.maximumHeight() == 0) {
            g.drawString("No buildings", x + 10, y + 68);
        } else {
            String range = String.format(Locale.ROOT, "%.1f - %.1f m",
                    colorRamp.minimumHeight(), colorRamp.maximumHeight());
            g.drawString(range, x + 10, y + 68);
        }
    }

    private void drawScaleBar(Graphics2D g) {
        if (zoom <= 0) {
            return;
        }
        double targetMetres = 100 * raster.resolution / zoom;
        double distance = niceDistance(targetMetres);
        double pixels = distance / raster.resolution * zoom;
        double maximumPixels = Math.max(1, getWidth() - 40.0);
        if (pixels > maximumPixels) {
            distance *= maximumPixels / pixels;
            pixels = maximumPixels;
        }

        int x = 16;
        int y = getHeight() - 24;
        int barWidth = Math.max(1, (int) Math.round(pixels));
        g.setColor(new Color(255, 255, 255, 220));
        g.fillRoundRect(x - 5, y - 19, barWidth + 10, 28, 6, 6);
        g.setColor(Color.BLACK);
        g.setStroke(new BasicStroke(2));
        g.drawLine(x, y, x + barWidth, y);
        g.drawLine(x, y - 4, x, y + 2);
        g.drawLine(x + barWidth, y - 4, x + barWidth, y + 2);
        g.drawString(formatDistance(distance), x, y - 6);
    }

    private void drawNorthArrow(Graphics2D g) {
        int centerX = getWidth() - 32;
        int top = 22;
        g.setColor(new Color(255, 255, 255, 220));
        g.fillOval(centerX - 18, top - 8, 36, 54);
        g.setColor(Color.BLACK);
        g.drawString("N", centerX - 4, top + 2);
        g.setStroke(new BasicStroke(2));
        g.drawLine(centerX, top + 34, centerX, top + 10);
        Polygon arrow = new Polygon(
                new int[]{centerX, centerX - 6, centerX + 6},
                new int[]{top + 8, top + 19, top + 19}, 3);
        g.fillPolygon(arrow);
    }

    private static double niceDistance(double target) {
        if (!(target > 0) || !Double.isFinite(target)) {
            return 1;
        }
        double magnitude = Math.pow(10, Math.floor(Math.log10(target)));
        double normalized = target / magnitude;
        double nice = normalized <= 1 ? 1 : normalized <= 2 ? 2 : normalized <= 5 ? 5 : 10;
        return nice * magnitude;
    }

    private static String formatDistance(double distance) {
        return distance >= 1000
                ? String.format(Locale.ROOT, "%.1f km", distance / 1000)
                : String.format(Locale.ROOT, "%.0f m", distance);
    }

    private static int doubleClickInterval() {
        Object interval = Toolkit.getDefaultToolkit().getDesktopProperty("awt.multiClickInterval");
        return interval instanceof Integer ? Math.max(1, (Integer) interval) : 500;
    }

    private static double cellCenter(int index, double extent, double cellSize) {
        double start = index * cellSize;
        return start + Math.min(cellSize, extent - start) / 2;
    }

    private static Raster requireRaster(Raster raster) {
        if (raster == null) {
            throw new IllegalArgumentException("City raster must not be null");
        }
        return raster;
    }

    private static BufferedImage renderOverlay(OverlayLayer overlay, Raster raster) {
        Layer layer = overlay.layer();
        BufferedImage image = new BufferedImage(raster.nCols, raster.nRows, BufferedImage.TYPE_INT_ARGB);
        int alpha = Math.round(overlay.opacity() * overlay.color().getAlpha());
        int argb = new Color(overlay.color().getRed(), overlay.color().getGreen(),
                overlay.color().getBlue(), alpha).getRGB();
        for (int row = 0; row < raster.nRows; row++) {
            if (layer.values[row] == null || layer.values[row].length != raster.nCols) {
                throw new IllegalArgumentException("Overlay raster has invalid row " + row);
            }
            for (int col = 0; col < raster.nCols; col++) {
                double value = layer.values[row][col];
                if (Double.isFinite(value) && value != 0 && value != layer.nullValue) {
                    image.setRGB(col, row, argb);
                }
            }
        }
        return image;
    }

    private static void validateAlignment(Layer overlay, Raster raster) {
        if (overlay == null) {
            throw new IllegalArgumentException("Overlay raster must not be null");
        }
        if (overlay.values == null || overlay.values.length != overlay.nRows
                || overlay.origin == null || overlay.origin.length < 2) {
            throw new IllegalArgumentException("Overlay raster must have valid values and grid metadata");
        }
        if (overlay.nRows != raster.nRows || overlay.nCols != raster.nCols
                || overlay.resolution != raster.resolution
                || overlay.origin[0] != raster.origin[0] || overlay.origin[1] != raster.origin[1]) {
            throw new IllegalArgumentException("Overlay raster must match the city grid");
        }
    }

    public record MarkerPoint(int row, int col, String label, Color color) {
        public MarkerPoint {
            if (row < 0 || col < 0) {
                throw new IllegalArgumentException("Marker row and column must not be negative");
            }
            Objects.requireNonNull(label, "Marker label must not be null");
            Objects.requireNonNull(color, "Marker color must not be null");
        }
    }

    public record RadiusCircle(int row, int col, double radiusMetres, Color color) {
        public RadiusCircle {
            if (row < 0 || col < 0) {
                throw new IllegalArgumentException("Radius circle row and column must not be negative");
            }
            if (!Double.isFinite(radiusMetres) || radiusMetres < 0) {
                throw new IllegalArgumentException("Radius must be finite and non-negative");
            }
            Objects.requireNonNull(color, "Radius circle color must not be null");
        }
    }

    public record OverlayLayer(Layer layer, Color color, float opacity) {
        public OverlayLayer {
            Objects.requireNonNull(layer, "Overlay raster must not be null");
            Objects.requireNonNull(color, "Overlay color must not be null");
            if (!Float.isFinite(opacity) || opacity < 0 || opacity > 1) {
                throw new IllegalArgumentException("Overlay opacity must be between 0 and 1");
            }
        }
    }

    private final class WheelZoomHandler implements MouseWheelListener {
        @Override
        public void mouseWheelMoved(MouseWheelEvent event) {
            if (raster == null) {
                return;
            }
            if (zoom == 0) {
                fitToView();
            }
            double mapX = (event.getX() - offsetX) / zoom;
            double mapY = (event.getY() - offsetY) / zoom;
            double factor = Math.pow(1.12, -event.getPreciseWheelRotation());
            double newZoom = Math.max(MIN_ZOOM, Math.min(MAX_ZOOM, zoom * factor));
            offsetX = event.getX() - mapX * newZoom;
            offsetY = event.getY() - mapY * newZoom;
            zoom = newZoom;
            repaint();
            event.consume();
        }
    }

    private record Point(int x, int y) {
    }

    private record CellHit(int row, int col, double x, double y, double value) {
    }
}
