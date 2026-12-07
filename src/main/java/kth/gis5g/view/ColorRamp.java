package kth.gis5g.view;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;

import se.kth.ag2411.mapalgebra.Layer;

public final class ColorRamp {
    private static final Color TRANSPARENT = new Color(0, 0, 0, 0);

    private final double minimumHeight;
    private final double maximumHeight;
    private final Color streetColor;
    private final Color lowHeightColor;
    private final Color highHeightColor;

    public ColorRamp(double minimumHeight, double maximumHeight) {
        this(minimumHeight, maximumHeight,
                new Color(150, 150, 150),
                new Color(255, 244, 170),
                new Color(139, 0, 0));
    }

    public ColorRamp(double minimumHeight, double maximumHeight,
            Color streetColor, Color lowHeightColor, Color highHeightColor) {
        if (!Double.isFinite(minimumHeight) || minimumHeight < 0
                || !Double.isFinite(maximumHeight) || maximumHeight < minimumHeight) {
            throw new IllegalArgumentException("Height range must be finite, non-negative, and ordered");
        }
        if (streetColor == null || lowHeightColor == null || highHeightColor == null) {
            throw new IllegalArgumentException("Ramp colors must not be null");
        }
        this.minimumHeight = minimumHeight;
        this.maximumHeight = maximumHeight;
        this.streetColor = streetColor;
        this.lowHeightColor = lowHeightColor;
        this.highHeightColor = highHeightColor;
    }

    public static ColorRamp forRaster(Layer raster) {
        if (raster == null) {
            throw new IllegalArgumentException("Raster must not be null");
        }
        double minimum = Double.POSITIVE_INFINITY;
        double maximum = Double.NEGATIVE_INFINITY;
        for (int row = 0; row < raster.nRows; row++) {
            for (int col = 0; col < raster.nCols; col++) {
                double value = raster.values[row][col];
                if (!isNoData(value, raster.nullValue) && Double.isFinite(value) && value > 0) {
                    minimum = Math.min(minimum, value);
                    maximum = Math.max(maximum, value);
                }
            }
        }
        return minimum == Double.POSITIVE_INFINITY
                ? new ColorRamp(0, 0)
                : new ColorRamp(minimum, maximum);
    }

    public Color colorFor(double value, double noDataValue) {
        return new Color(argbFor(value, noDataValue), true);
    }

    public int argbForValue(double value, double noDataValue) {
        return argbFor(value, noDataValue);
    }

    private int argbFor(double value, double noDataValue) {
        if (isNoData(value, noDataValue) || !Double.isFinite(value)) {
            return TRANSPARENT.getRGB();
        }
        if (value == 0) {
            return streetColor.getRGB();
        }
        double fraction = maximumHeight == minimumHeight
                ? 0
                : (value - minimumHeight) / (maximumHeight - minimumHeight);
        double clamped = Math.max(0, Math.min(1, fraction));
        int red = interpolate(lowHeightColor.getRed(), highHeightColor.getRed(), clamped);
        int green = interpolate(lowHeightColor.getGreen(), highHeightColor.getGreen(), clamped);
        int blue = interpolate(lowHeightColor.getBlue(), highHeightColor.getBlue(), clamped);
        int alpha = interpolate(lowHeightColor.getAlpha(), highHeightColor.getAlpha(), clamped);
        return (alpha << 24) | (red << 16) | (green << 8) | blue;
    }

    public Color colorAt(double fraction) {
        double clamped = Math.max(0, Math.min(1, fraction));
        int red = interpolate(lowHeightColor.getRed(), highHeightColor.getRed(), clamped);
        int green = interpolate(lowHeightColor.getGreen(), highHeightColor.getGreen(), clamped);
        int blue = interpolate(lowHeightColor.getBlue(), highHeightColor.getBlue(), clamped);
        int alpha = interpolate(lowHeightColor.getAlpha(), highHeightColor.getAlpha(), clamped);
        return new Color(red, green, blue, alpha);
    }

    public BufferedImage render(Layer raster) {
        if (raster == null || raster.values == null || raster.values.length != raster.nRows) {
            throw new IllegalArgumentException("Raster must have valid cell values");
        }
        BufferedImage image = new BufferedImage(raster.nCols, raster.nRows, BufferedImage.TYPE_INT_ARGB);
        int[] pixels = ((DataBufferInt) image.getRaster().getDataBuffer()).getData();
        for (int row = 0; row < raster.nRows; row++) {
            if (raster.values[row] == null || raster.values[row].length != raster.nCols) {
                throw new IllegalArgumentException("Raster has invalid row " + row);
            }
            for (int col = 0; col < raster.nCols; col++) {
                pixels[row * raster.nCols + col] = argbFor(raster.values[row][col], raster.nullValue);
            }
        }
        return image;
    }

    public double minimumHeight() {
        return minimumHeight;
    }

    public double maximumHeight() {
        return maximumHeight;
    }

    public Color streetColor() {
        return streetColor;
    }

    public Color lowHeightColor() {
        return lowHeightColor;
    }

    public Color highHeightColor() {
        return highHeightColor;
    }

    private static int interpolate(int from, int to, double fraction) {
        return (int) Math.round(from + (to - from) * fraction);
    }

    private static boolean isNoData(double value, double noDataValue) {
        return Double.isNaN(value) || value == noDataValue;
    }
}
