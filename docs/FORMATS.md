# City files

The **Save City** command writes three files with a shared basename. Selecting
`my-city.asc` or `my-city` produces `my-city.asc`, `my-city.prj`, and
`my-city.properties` in the selected directory.

## ASCII grid (`.asc`)

This is the legacy `Layer` ASCII-grid format, written with one decimal place using
the legacy `save(String, int)` overload. The six header records are written in this
order:

```text
ncols         <column count>
nrows         <row count>
xllcorner     <lower-left x coordinate>
yllcorner     <lower-left y coordinate>
cellsize      <cell size>
NODATA_value  <NoData value>
```

Cell values follow as whitespace-separated rows, top row first. Cell values and
fractional header values are rounded to one decimal place. City street/open-ground
cells are `0.0`; positive values are building heights; NoData cells use the header's
sentinel.

## Projection (`.prj`)

The file contains this ESRI WKT1 definition of SWEREF99 TM (EPSG:3006), followed by
a newline:

```text
PROJCS["SWEREF99_TM",GEOGCS["GCS_SWEREF99",DATUM["D_SWEREF99",SPHEROID["GRS_1980",6378137.0,298.257222101]],PRIMEM["Greenwich",0.0],UNIT["Degree",0.0174532925199433]],PROJECTION["Transverse_Mercator"],PARAMETER["False_Easting",500000.0],PARAMETER["False_Northing",0.0],PARAMETER["Central_Meridian",15.0],PARAMETER["Scale_Factor",0.9996],PARAMETER["Latitude_Of_Origin",0.0],UNIT["Meter",1.0],AUTHORITY["EPSG","3006"]]
```

This projection is assigned when saving; an imported ASCII grid does not itself
identify its coordinate reference system.

## Generator metadata (`.properties`)

The sidecar is UTF-8 Java Properties data. Its format header is:

```properties
format=5gis-city
version=1
cityParams.available=true
```

When `cityParams.available=true`, the following keys are also written. Double values
use Java's locale-independent round-trip representation; enum values use their Java
enum names.

```properties
cityParams.widthMetres=<double>
cityParams.heightMetres=<double>
cityParams.cellSize=<double>
cityParams.numBlocks=<integer>
cityParams.streetWidth=<double>
cityParams.seed=<long>
cityParams.seedStyle=<RANDOM|JITTERED_GRID|RELAXED>
cityParams.jitter=<double>
cityParams.lloydIterations=<integer>
cityParams.emptyFraction=<double>
cityParams.borderStreet=<true|false>
cityParams.mode=<UNIFORM_RANDOM|CITY_CENTER_FALLOFF|CONSTANT>
cityParams.baseHeight=<double>
cityParams.centerBoost=<double>
cityParams.noiseSigma=<double>
cityParams.floorHeight=<double>
cityParams.maxHeight=<double>
```

These are all `CityParams` fields needed to regenerate a generated city with the same
seed and settings. For an imported grid with no such metadata, the sidecar instead
contains:

```properties
format=5gis-city
version=1
cityParams.available=false
```

The application does not substitute the current generator controls and imply that
they reproduce the imported raster.

## Opening and image export

**Open City** reads any supported `.asc` through the legacy reader and registers it
as the `city` layer. A neighboring `.properties` file is optional; when it contains
available parameters, those values are restored in the Generator panel. **Export
Image** writes the current raster-view component as PNG, including its current zoom,
overlays, markers, legend, scale bar, and north arrow.

## SpotFind station CSV

Open a raster or generate a city before choosing **Import stations** in SpotFind.
The UTF-8 CSV needs a header with either `row,col` (zero-based from the top-left
cell) or `x,y` (in the raster's coordinate system). When both pairs are present,
SpotFind uses `x,y`. A point is placed in the cell that contains it. Each station
needs a distinct cell with valid elevation. SpotFind uses the current raster's
surface height and the radius in the panel. An optional `antenna_height` column
overrides the panel's antenna height for that station.

```csv
row,col,antenna_height
3,4,12
8,15,
```

In **Fixed station count**, K is the number of new stations to add. Set it to 0
to calculate the imported stations' coverage alone. In **Target coverage**,
SpotFind adds stations when the imported coverage is below the target. Export
includes the imported and newly selected stations, so its `stations.csv` can be
imported again. Imports are tied to the active raster, and loading another
raster clears the imported list.
