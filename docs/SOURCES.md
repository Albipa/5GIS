# Source Documentation

This file records code sources used or considered for reuse. The imported legacy files are
identified below; no external or internet code has been used.

## Legacy/course sources

| Original file | Exercise/package | Reuse | Licence/source status |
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

The legacy files were copied into their corresponding `src/main/java` packages for Maven compilation.
The following adaptations and algorithms are in use:

| Adapted file | Changes | Reason |
|---|---|---|
| `src/main/java/se/kth/ag2411/mapalgebra/Layer.java` (from `Legacy/Layer.java`) | Kept both legacy constructors and public fields. Replaced the silent positional ASCII-grid read with validated, case-insensitive header parsing, support for `xllcenter`/`yllcenter` converted to the legacy lower-left-corner origin, wrapped cell rows, dimensional/line-specific errors, and explicit UTF-8. Added `save(String, int)` for locale-independent configurable decimals; retained `save(String)` with six decimal places and stopped truncating fractional grid metadata. Exposed nodata-aware `getMin()`/`getMax()` (NaN for all-nodata rasters), safe all-nodata image scaling, deep-copy/blank helpers, and `sum` overloads. Updated `localSum` to validate origin and treat NaN as nodata. | Meet raster/ASCII-grid requirements while reusing the existing `Layer` implementation and preserving its API. |
| `src/main/java/se/kth/ag2411/mapalgebra/CityGenerator.java` | New seeded generator grows random four-connected building footprints on one output raster. Valid unbuilt cells remain 0 (street/open ground); each footprint receives one positive height in floor-height increments (3 m by default); Nodata extent cells remain Nodata. | No legacy city/building-layout generator exists. The implementation uses the legacy `Layer` grid and `blankLike` helper rather than creating terrain, landclass, or block-ID layers. |
| `src/main/java/se/kth/ag2411/mapalgebra/Layer.java#quantize(int, String)` | Added equal-width quantization over valid raster min/max, preserving Nodata and using one-based class IDs; constant valid rasters map to class 1. | The legacy class has no quantizer. This remains a generic map-algebra helper and is not used to construct city heights. |

`Legacy/Layer.java` remains unchanged as the read-only original. Changes in the imported copy are marked
with `// MODIFIED (generator project): ...` in source. Focused raster tests are in
`src/test/java/se/kth/ag2411/mapalgebra/LayerAsciiGridTest.java`; city generator tests are in
`src/test/java/se/kth/ag2411/mapalgebra/CityGeneratorTest.java`.

Any future reused or adapted legacy file must add:

- What was changed.
- Why the change was necessary.
- Any newly recorded bug fix or behaviour deviation.
- The corresponding `// MODIFIED (generator project): <what and why>` marker in source.
