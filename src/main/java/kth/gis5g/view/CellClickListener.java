package kth.gis5g.view;

@FunctionalInterface
public interface CellClickListener {
    void onCellClick(int row, int col);
}
