# Algorithms and raster formats

This document describes the code currently in the repository. It distinguishes
unchanged course code, adapted legacy code, and new application code.

## Code provenance

### Unchanged legacy

The original files under `Legacy/` remain unchanged. The imported copies of
`Ex03.java`, `Ex04.java`, `Network.java`, `Node.java`, and `Arc.java` also match
their originals; they are legacy CLI/network functionality and are not used by
the city generator.

### Modified legacy

- `src/main/java/se/kth/ag2411/mapalgebra/Layer.java` retains the legacy raster
  storage/API and map-algebra operations, with adapted ASCII-grid I/O,
  Nodata-aware extrema, copy/blank helpers, sum overloads, and quantization.
- `src/main/java/se/kth/ag2411/mapalgebra/MapPanel.java` retains the legacy
  scaled-image painting and adds a protected drawing hook. `RasterView` extends
  this component.

The exact origins, adaptations, and source/licence status are tracked in
[SOURCES.md](SOURCES.md); the inventory is in [LEGACY_INVENTORY.md](LEGACY_INVENTORY.md).

### New application code

`CityParams`, `CityGenerator`, and generator `Raster` implement the city
algorithm. `CityFileService` composes the adapted `Layer` ASCII reader/writer
with projection and parameter sidecars. `Project`, the Swing workbench, and
`RasterView` are application code; they do not replace the legacy CLI.

## Raster and coordinate conventions

The generated grid has `ceil(widthMetres / cellSize)` columns and
`ceil(heightMetres / cellSize)` rows. Column zero starts at the west edge;
row zero is the north/top row. Cell sample points are at cell centres. The last
row or column can be narrower than `cellSize` when the requested extent is not
an exact multiple of it.

Generated values are one height per Voronoi seed (building block), or `0` for
street/open ground. Generated city cells are not Nodata; imported ASCII grids
may contain their declared Nodata value or `NaN`.

## New code: seed placement

Geometry uses a `Random` initialized from `CityParams.seed`. Height assignment
uses a separate `Random` seeded with that seed XOR a fixed salt, so height
randomness is independent of seed-placement draws.

### `RANDOM`

```text
minimumDistance = 0.5 * sqrt(mapArea / numberOfBlocks)
for each requested seed:
    try at most 1000 candidates sampled uniformly within the map
    accept the first candidate at least minimumDistance from every accepted seed
    if none is accepted: fail with a placement error
```

### `JITTERED_GRID`

```text
side = ceil(sqrt(numberOfBlocks))
gridWidth = mapWidth / side
gridHeight = mapHeight / side
for seed index i from 0 to numberOfBlocks - 1:
    row = floor(i / side); column = i modulo side
    x = (column + 0.5) * gridWidth + uniform(-jitter, +jitter) * gridWidth
    y = (row + 0.5) * gridHeight + uniform(-jitter, +jitter) * gridHeight
```

Only the first `numberOfBlocks` cells of the square grid are used. `jitter` is
validated to the range 0 through 0.5.

### `RELAXED`

Start with the same jittered-grid seeds. For each Lloyd iteration, create a
coarse, evenly spaced set of sample points. Its target count is at least 10,000
and at least four times the seed count, with at most 1,000,000 actual samples.
Assign each sample to its nearest seed; move each seed to the mean of its
assigned samples. A seed with no assigned samples stays in place. Zero
iterations leaves the initial jittered grid unchanged.

## New code: height model

Each seed is selected as empty when a draw from the height random stream is
less than `emptyFraction`; an empty seed has height `0`. Otherwise, calculate a
raw height using the selected mode:

```text
CONSTANT:
    raw = baseHeight

UNIFORM_RANDOM:
    low = max(floorHeight, min(baseHeight, highestFullFloorAtOrBelow(maxHeight)))
    raw = low + uniform(0, highestFullFloorAtOrBelow(maxHeight) - low)

CITY_CENTER_FALLOFF:
    radius = max(cellSize, min(mapWidth, mapHeight) / 2)
    distance = distance(seed, mapCentre)
    raw = baseHeight
          + centerBoost * exp(-(distance / radius)^2)
          + noiseSigma * Gaussian(0, 1)
```

For a non-empty seed, clamp `raw` to at least one floor and no higher than the
highest complete floor that fits under `maxHeight`, then round to the nearest
`floorHeight` multiple. The result is one height shared by every non-street
cell owned by that seed.

## New code: raster Voronoi and street distance

The generator evaluates each raster cell independently and parallelizes over
rows. For cell `(row, column)`, its sample point `(x, y)` is the cell centre;
the world `y` coordinate is measured down from map height to match the
top-first raster rows.

```text
owner = seed with minimum squared distance to (x, y)

street = borderStreet
         AND minimum distance from (x, y) to any map edge < streetWidth / 2

if not street AND streetWidth > 0:
    edgeDistance = +infinity
    for every seed b other than owner a:
        seedDistance = distance(a, b)
        if seedDistance > 0:
            candidate = (distanceSquared((x,y), b)
                         - distanceSquared((x,y), a)) / (2 * seedDistance)
            edgeDistance = min(edgeDistance, candidate)
    street = edgeDistance < streetWidth / 2

cell value = 0 if street else height[owner]
```

The edge formula gives the perpendicular distance from the cell point to the
perpendicular bisector between the nearest seed and another seed. Taking the
minimum across other seeds gives the distance to the nearest Voronoi edge.
Comparisons are strict: a point exactly at the half-width threshold is not
classified as street. Equal seed distances are resolved by the first seed in
the generated list.

Each cell is written by exactly one row task; random draws are completed before
parallel rasterization. Therefore output values are deterministic for the same
parameters and seed. Progress callbacks are serialized while row tasks finish.
The straightforward implementation is `O(numberOfCells * numberOfSeeds)` for
rasterization; relaxed placement additionally scans its coarse samples against
all seeds on every Lloyd iteration.

## Modified legacy: ASCII-grid reader and writer

### Reader pseudocode

```text
open UTF-8 input
read exactly six header lines:
    split each into key and value
    lowercase key with Locale.ROOT
    reject unknown or duplicate keys; parse the value as a number
require ncols, nrows, cellsize, NODATA_value
require exactly one of xllcorner/xllcenter and one of yllcorner/yllcenter
validate positive integral dimensions, safe cell count, and positive finite cellsize
if an origin is a centre coordinate:
    convert its lower-left origin to centre - cellsize / 2
allocate [nrows][ncols]
parse every whitespace-separated value token, regardless of line wrapping
ignore blank data lines; reject excess values and reject EOF before all cells arrive
```

Errors identify the input path and line number. Header values can be in any
order among the first six lines, and header keys are case-insensitive. Row
wrapping is accepted because data tokens are consumed in row-major order,
starting at the top row.

### Writer pseudocode

```text
validate decimalPlaces is between 0 and 15
open UTF-8 output
write ncols, nrows, xllcorner, yllcorner, cellsize, NODATA_value
format numeric values with fixed decimalPlaces and Locale.ROOT
for each raster row from top to bottom:
    write all cell values separated by spaces on one line
```

`save(path)` keeps the legacy signature and writes six decimal places.
`save(path, decimalPlaces)` provides explicit precision. City file saving calls
the adapted writer with one decimal place; parameter sidecars retain full
round-trip numeric precision separately. Extrema ignore both the declared
Nodata sentinel and `NaN`; an all-Nodata layer reports `NaN` for both extrema.
