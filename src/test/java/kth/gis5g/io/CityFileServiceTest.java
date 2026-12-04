package kth.gis5g.io;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import kth.gis5g.generator.CityGenerator;
import kth.gis5g.generator.CityParams;
import kth.gis5g.generator.Raster;
import se.kth.ag2411.mapalgebra.Layer;

class CityFileServiceTest {
    @TempDir
    Path temporaryDirectory;

    @Test
    void preservesAnExistingAsciiExtensionCase() {
        Path selected = temporaryDirectory.resolve("External.ASC");

        assertEquals(selected.toAbsolutePath().normalize(), CityFileService.asciiPath(selected));
    }

    @Test
    void savesAndRestoresEveryCityParameter() throws IOException {
        CityParams params = params();
        Raster raster = CityGenerator.generate(params, (completed, total) -> { });
        Path ascii = temporaryDirectory.resolve("round-trip.asc");

        CityFileService.saveCity(ascii, raster, params);
        CityFileService.CityDocument loaded = CityFileService.loadCity(ascii);

        assertEquals(params, loaded.cityParams());
        assertEquals("city", loaded.raster().name);
        assertEquals(params.widthMetres(), loaded.raster().widthMetres);
        assertEquals(params.heightMetres(), loaded.raster().heightMetres);
        String firstCell = Files.readAllLines(ascii).get(6).trim().split("\\s+")[0];
        assertTrue(firstCell.matches("-?\\d+\\.\\d"));
        assertEquals(CityFileService.SWEREF99_TM_WKT,
                Files.readString(CityFileService.projectionPath(ascii)).trim());
        assertTrue(Files.exists(CityFileService.propertiesPath(ascii)));
    }

    @Test
    void importsAnAsciiGridWithoutParametersAndMarksThemUnavailableOnSave() throws IOException {
        Layer source = new Layer("external", 2, 2, new double[]{500000, 6500000}, 2, -9999);
        source.values[0][0] = 4;
        source.values[0][1] = 0;
        source.values[1][0] = 6;
        source.values[1][1] = -9999;
        Path externalAscii = temporaryDirectory.resolve("external.asc");
        source.save(externalAscii.toString(), 1);

        CityFileService.CityDocument imported = CityFileService.loadCity(externalAscii);

        assertNull(imported.cityParams());
        assertEquals("city", imported.raster().name);
        assertEquals(500000, imported.raster().origin[0]);
        assertEquals(6500000, imported.raster().origin[1]);
        assertEquals(4, imported.raster().values[0][0]);

        Path savedAscii = temporaryDirectory.resolve("imported-copy.asc");
        CityFileService.saveCity(savedAscii, imported.raster(), imported.cityParams());
        assertNull(CityFileService.loadCity(savedAscii).cityParams());
        assertTrue(Files.readString(CityFileService.propertiesPath(savedAscii))
                .contains("cityParams.available=false"));
    }

    private CityParams params() {
        return new CityParams(4.5, 3.5, 1.5, 1, 0, 9031,
                CityParams.SeedStyle.JITTERED_GRID, 0.25, 2, 0.125, true,
                CityParams.HeightMode.CITY_CENTER_FALLOFF, 6, 21, 1.5, 3, 60);
    }
}
