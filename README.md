# 5GIS
Optimal 5G tower planner and raster-based city generator.

## Run the desktop application

The Swing workbench is launched by `kth.gis5g.ui.MainFrame`:

```powershell
mvn package
java -jar target\5gis-0.1.0-SNAPSHOT-desktop.jar
```

The `-desktop.jar` is the Swing application. The regular
`5gis-0.1.0-SNAPSHOT.jar` keeps the Spring Boot `Application` entry point.
Double-clicking the desktop JAR also requires Java to be installed and `.jar`
files to be associated with Java; running the command above avoids relying on
that Windows association.

Run the automated tests with `mvn test`.

The workbench provides city-generation controls on the left, a pan/zoom raster view
in the centre, and generation progress and cell coordinates along the bottom.
Generated rasters are stored in the in-memory `Project` under the layer name `city`. The File
menu supports saving/opening city rasters and exporting the current view to PNG.
City raster sidecars and their exact layouts are documented in
[docs/FORMATS.md](docs/FORMATS.md).
The generator and raster I/O are described in [docs/ALGORITHMS.md](docs/ALGORITHMS.md);
the guide for adding workbench tools is [docs/EXTENDING.md](docs/EXTENDING.md).


## Overall Architecture

<img width="1511" height="1384" alt="image" src="image\architecture.png" />

MainFrame keeps the input Layers and the selected Stations, and calls SitePlanner when the user clicks run.
SitePlanner only reads the layers. It creates candidate Stations, fills in each one's coverage, and returns the best K. It also builds the coverage map as a new Layer and computes the covered population percentage.
Exporting needs no extra class. The coverage map uses Layer.save(), and the station CSV is a short loop inside exportResults().