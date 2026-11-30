package kth.gis5g.view;

@FunctionalInterface
public interface CellHoverListener {
    void onCellHover(int row, int col, double x, double y, double value);
}
