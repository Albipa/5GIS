package signalplanner;

/**
 * One (candidate or selected) base station.
 * Position is stored as row/col in the elevation raster; x/y come from Layer.getX/getY.
 */
public class Station {

    private int row;
    private int col;
    private double groundHeight;   // elevation at the station cell
    private double antennaHeight;  // height of the antenna above the ground/roof
    private double radius;         // coverage radius in map units (e.g. metres)
    private boolean[][] coverage;  // true = cell is visible from this station
    private int coveredCells;      // number of covered cells (population will replace this later)

    public Station(int row, int col, double groundHeight, double antennaHeight, double radius) {
        this.row = row;
        this.col = col;
        this.groundHeight = groundHeight;
        this.antennaHeight = antennaHeight;
        this.radius = radius;
    }

    /** Absolute height of the antenna tip, used as the viewpoint for line of sight. */
    public double getAntennaElevation() {
        return groundHeight + antennaHeight;
    }

    public int getRow() { return row; }
    public int getCol() { return col; }
    public double getGroundHeight() { return groundHeight; }
    public double getAntennaHeight() { return antennaHeight; }
    public double getRadius() { return radius; }

    public boolean[][] getCoverage() { return coverage; }
    public void setCoverage(boolean[][] coverage) { this.coverage = coverage; }

    public int getCoveredCells() { return coveredCells; }
    public void setCoveredCells(int coveredCells) { this.coveredCells = coveredCells; }
}
