# 5GIS
Optimal 5G tower planner and raster-based city generator.

## Run the desktop application

The Swing workbench is launched by `kth.gis5g.ui.MainFrame`:

```powershell
mvn compile
java -cp target\classes kth.gis5g.ui.MainFrame
```

Run the automated tests with `mvn test`.

The workbench provides city-generation controls on the left, a pan/zoom raster view
in the centre, and generation progress and cell coordinates along the bottom. Generated
rasters are stored in the in-memory `Project` under the layer name `city`. The File
menu supports saving/opening city rasters and exporting the current view to PNG.
City raster sidecars and their exact layouts are documented in
[docs/FORMATS.md](docs/FORMATS.md).
The generator and raster I/O are described in [docs/ALGORITHMS.md](docs/ALGORITHMS.md);
the guide for adding workbench tools is [docs/EXTENDING.md](docs/EXTENDING.md).