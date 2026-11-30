package kth.gis5g.view;

import java.awt.Color;
import java.awt.BorderLayout;
import java.util.List;

import javax.swing.JFrame;
import javax.swing.SwingUtilities;

import kth.gis5g.generator.CityGenerator;
import kth.gis5g.generator.CityParams;
import kth.gis5g.generator.Raster;

public final class RasterDemo {

    private RasterDemo() {
    }

    public static void main(String[] args) {
        CityParams params = new CityParams(
                120, 90, 1, 49, 5, 42,
                CityParams.SeedStyle.JITTERED_GRID, 0.25, 0, 0.12, true,
                CityParams.HeightMode.CITY_CENTER_FALLOFF, 6, 24, 2, 3, 60);
        Raster city = CityGenerator.generate(params, (completed, total) -> { });

        SwingUtilities.invokeLater(() -> {
            RasterView view = new RasterView(city);
            view.setMarkers(List.of(new RasterView.MarkerPoint(
                    city.nRows / 2, city.nCols / 2, "Tower", Color.BLUE)));
            view.setCellClickListener((row, col) ->
                    System.out.println("Selected cell row=" + row + ", col=" + col));
            view.setCellHoverListener((row, col, x, y, value) -> { });

            JFrame frame = new JFrame("5GIS Raster View Demo");
            frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
            frame.setLayout(new BorderLayout());
            frame.add(view, BorderLayout.CENTER);
            frame.pack();
            frame.setLocationRelativeTo(null);
            frame.setVisible(true);
            view.fitToView();
        });
    }
}
