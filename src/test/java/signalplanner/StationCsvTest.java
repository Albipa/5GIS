package signalplanner;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import kth.gis5g.generator.Raster;

class StationCsvTest {
    @TempDir
    Path tempDir;

    @Test
    void readsExportedCoordinatesAndUsesTheCurrentSurfaceHeight() throws IOException {
        Layer elevation = elevation();
        Path csv = Files.writeString(tempDir.resolve("stations.csv"),
                "\uFEFFid,x,y,row,col,ground_height,antenna_height\n1,10.5,21.5,0,0,99,14\n");

        Station station = StationCsv.read(csv, elevation).get(0).toStation(elevation, 8, 40);

        assertEquals(0, station.getRow());
        assertEquals(0, station.getCol());
        assertEquals(6, station.getGroundHeight());
        assertEquals(14, station.getAntennaHeight());
        assertEquals(40, station.getRadius());
    }

    @Test
    void readsZeroBasedCellsAndAppliesTheDefaultAntennaHeight() throws IOException {
        Layer elevation = elevation();
        Path csv = Files.writeString(tempDir.resolve("stations.csv"), "row,col,antenna_height\n1,0,\n");

        Station station = StationCsv.read(csv, elevation).get(0).toStation(elevation, 8, 40);

        assertEquals(1, station.getRow());
        assertEquals(0, station.getCol());
        assertEquals(0, station.getGroundHeight());
        assertEquals(8, station.getAntennaHeight());
    }

    @Test
    void rejectsOutsideNoDataAndDuplicateCellsWithLineNumbers() throws IOException {
        Layer elevation = elevation();
        Path csv = tempDir.resolve("stations.csv");
        Files.writeString(csv, "x,y\n12,21\n");
        assertTrue(assertThrows(IOException.class, () -> StationCsv.read(csv, elevation))
                .getMessage().contains("Line 2: The station is outside"));

        Files.writeString(csv, "row,col\n1,1\n");
        assertTrue(assertThrows(IOException.class, () -> StationCsv.read(csv, elevation))
                .getMessage().contains("Line 2: The station is on a NoData cell"));

        Files.writeString(csv, "x,y\n10.5,21.5\n10.75,21.25\n");
        assertTrue(assertThrows(IOException.class, () -> StationCsv.read(csv, elevation))
                .getMessage().contains("Line 3: A station already occupies"));
    }

    private static Layer elevation() {
        var source = new se.kth.ag2411.mapalgebra.Layer(
                "elevation", 2, 2, new double[]{10, 20}, 1, -9999);
        source.values[0][0] = 6;
        source.values[1][1] = -9999;
        return new Layer(Raster.fromLayer(source));
    }
}
