# Source Documentation

This file records code sources used or considered for reuse. No legacy file has been copied or modified yet.

## Legacy/course sources

| Original file | Exercise/package | Planned reuse | Licence/source status |
|---|---|---|---|
| `Legacy/Layer.java` -> `src/main/java/se/kth/ag2411/mapalgebra/Layer.java` | `se.kth.ag2411.mapalgebra` / map-algebra exercise | Raster storage, ASCII grid construction/I/O shape, local sum, focal variety, zonal minimum, and basic rendering | Course exercise source; licence not identified in repository |
| `Legacy/Ex03.java` -> `src/main/java/se/kth/ag2411/mapalgebra/Ex03.java` | `se.kth.ag2411.mapalgebra` / map-algebra CLI exercise | Operation dispatch and basic Swing entry-point behavior; likely wrap/adapt rather than reuse as-is | Course exercise source; licence not identified in repository |
| `Legacy/MapPanel.java` -> `src/main/java/se/kth/ag2411/mapalgebra/MapPanel.java` | `se.kth.ag2411.mapalgebra` / Swing map panel exercise | Low-level scaled `BufferedImage` Swing rendering | Course exercise source; licence not identified in repository |
| `Legacy/Network.java` -> `src/main/java/se/kth/ag2411/network/Network.java` | `se.kth.ag2411.network` / network exercise | Forward-star graph container and CSV loading/saving intent | Course exercise source; licence not identified in repository |
| `Legacy/Node.java` -> `src/main/java/se/kth/ag2411/network/Node.java` | `se.kth.ag2411.network` / network exercise | Graph-node state and outgoing-arc list | Course exercise source; licence not identified in repository |
| `Legacy/Arc.java` -> `src/main/java/se/kth/ag2411/network/Arc.java` | `se.kth.ag2411.network` / network exercise | Weighted directed-arc representation | Course exercise source; licence not identified in repository |
| `Legacy/Ex04.java` -> `src/main/java/se/kth/ag2411/network/Ex04.java` | `se.kth.ag2411.network` / network CLI exercise | Network CLI entry point and print/save workflow | Course exercise source; licence not identified in repository |

## External sources

None identified. No internet or third-party code has been used for this inventory.

## Adaptation log

The legacy files were copied into their corresponding `src/main/java` packages for Maven compilation. The following adaptation was then made:

| Adapted file | Changes | Reason |
|---|---|---|
| `src/main/java/se/kth/ag2411/mapalgebra/Layer.java` (from `Legacy/Layer.java`) | Kept both legacy constructors and public fields. Replaced the silent positional ASCII-grid read with validated, case-insensitive header parsing, support for `xllcenter`/`yllcenter` converted to the legacy lower-left-corner origin, wrapped cell rows, dimensional/line-specific errors, and explicit UTF-8. Added `save(String, int)` for locale-independent configurable decimals; retained `save(String)` with six decimal places and stopped truncating fractional grid metadata. Exposed nodata-aware `getMin()`/`getMax()` (NaN for all-nodata rasters), safe all-nodata image scaling, deep-copy/blank helpers, and `sum` overloads. Updated `localSum` to validate origin and treat NaN as nodata. | Meet the raster/ASCII-grid requirements while reusing the existing `Layer` implementation and preserving its existing API. The new blank helpers initialize cells to the layer's nodata sentinel; the legacy constructor remains zero-initialized. |
| `src/main/java/se/kth/ag2411/mapalgebra/VoronoiStreetDistance.java` | New brute-force nearest-site scan. Reuses `Layer.blankLike` for output grids and existing raster metadata/NoData conventions. Each valid input cell is treated as a site whose value is its block ID; Nodata cells are ignored as sites and preserved as Nodata targets. Distances are Euclidean in cell units; equal-distance ties keep the first site in row-major order. | No legacy Voronoi street-distance algorithm exists (`Layer` only provides focal variety and `Network` has no node coordinates/distance algorithm). The nearest-site scan is therefore new; raster output creation is legacy-derived. |
| `src/main/java/se/kth/ag2411/mapalgebra/LloydRelaxation.java` | New Lloyd iteration over a seed-ID raster and a separate valid-domain mask. It assigns valid cells to nearest seeds with Euclidean cell distance and row-major tie-breaking, computes discrete region centroids, snaps them to distinct nearest valid domain cells, and preserves IDs/domain Nodata. Iteration count is an argument. Output raster uses legacy `Layer.blankLike`. | Legacy `Random` is used only for rendering colors, `zonalMinimum` computes minima rather than centroids, and no reusable point/vector or centroid class exists. Initial sites are supplied by the caller, so no random-site generator is needed; only Lloyd assignment/centroid relaxation is new. |
| `src/main/java/se/kth/ag2411/mapalgebra/Layer.java#quantize(int, String)` | Added equal-width quantization over valid raster min/max, preserving Nodata and using one-based class IDs; constant valid rasters map to class 1. | The legacy class has no quantizer. The new method reuses the existing nodata-aware extrema and legacy raster/blank helpers. |
| Terrain/building combination | Reuse imported `Layer.sum(Layer, String)` / `Layer.localSum` for aligned, same-grid cellwise addition; Nodata propagates when either input is Nodata. | Existing legacy cellwise sum directly implements this operation, so no duplicate combine algorithm is added. |

`Legacy/Layer.java` remains unchanged as the read-only original. Changes in the imported copy are marked with `// MODIFIED (generator project): ...` in source. Focused JUnit tests for these adaptations are in `src/test/java/se/kth/ag2411/mapalgebra/LayerAsciiGridTest.java`.

Voronoi-specific tests are in `src/test/java/se/kth/ag2411/mapalgebra/VoronoiStreetDistanceTest.java`. With the selected single-layer input contract and preserved Nodata mask, Nodata cells do not receive distance/block-ID values; use a separate valid output mask in a later interface if complete regions across Nodata cells are desired.

Lloyd relaxation tests are in `src/test/java/se/kth/ag2411/mapalgebra/LloydRelaxationTest.java`.

Any future reused or adapted legacy file must add:

- What was changed.
- Why the change was necessary.
- Any newly recorded bug fix or behaviour deviation.
- The corresponding `// MODIFIED (generator project): <what and why>` marker in source.
