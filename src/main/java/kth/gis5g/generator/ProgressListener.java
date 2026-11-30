package kth.gis5g.generator;

@FunctionalInterface
public interface ProgressListener {
    /** Called once per completed raster row; concurrent rendering callbacks are serialized. */
    void onProgress(int completedRows, int totalRows);
}
