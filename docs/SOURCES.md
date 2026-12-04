# Source Documentation

This file records code sources used or considered for reuse. The imported legacy files are
identified below. No external executable code has been used.

## Legacy/course sources

| Original file | Exercise/package | Reuse | Licence/source status |
|---|---|---|---|
| `Legacy/Layer.java` -> `src/main/java/se/kth/ag2411/mapalgebra/Layer.java` | `se.kth.ag2411.mapalgebra` / map-algebra exercise | Raster storage, ASCII grid construction/I/O shape, local sum, focal variety, zonal minimum, and basic rendering | Course exercise source; licence not identified in repository |
| `Legacy/Ex03.java` -> `src/main/java/se/kth/ag2411/mapalgebra/Ex03.java` | `se.kth.ag2411.mapalgebra` / map-algebra CLI exercise | Unchanged copy retained for legacy CLI behavior | Course exercise source; licence not identified in repository |
| `Legacy/MapPanel.java` -> `src/main/java/se/kth/ag2411/mapalgebra/MapPanel.java` | `se.kth.ag2411.mapalgebra` / Swing map panel exercise | Low-level scaled `BufferedImage` rendering, extended with a protected draw hook used by `RasterView` | Course exercise source; licence not identified in repository |
| `Legacy/Network.java` -> `src/main/java/se/kth/ag2411/network/Network.java` | `se.kth.ag2411.network` / network exercise | Forward-star graph container and CSV loading/saving intent | Course exercise source; licence not identified in repository |
| `Legacy/Node.java` -> `src/main/java/se/kth/ag2411/network/Node.java` | `se.kth.ag2411.network` / network exercise | Graph-node state and outgoing-arc list | Course exercise source; licence not identified in repository |
| `Legacy/Arc.java` -> `src/main/java/se/kth/ag2411/network/Arc.java` | `se.kth.ag2411.network` / network exercise | Weighted directed-arc representation | Course exercise source; licence not identified in repository |
| `Legacy/Ex04.java` -> `src/main/java/se/kth/ag2411/network/Ex04.java` | `se.kth.ag2411.network` / network CLI exercise | Network CLI entry point and print/save workflow | Course exercise source; licence not identified in repository |

## External sources

| Source | Use | Licence/source status |
|---|---|---|
| [EPSG:3006 ESRI WKT export](https://epsg.io/3006.esriwkt); [official EPSG registry entry](https://epsg.org/crs_3006/SWEREF99-TM.html) | SWEREF99 TM projection definition and EPSG authority ID written to city `.prj` files | CRS registry data; licence/terms not separately identified; no executable code copied. |

## Adaptation log

The legacy files were copied into their corresponding `src/main/java` packages for Maven compilation.
The following adaptations and algorithms are in use:

| Adapted file | Changes | Reason |
|---|---|---|
| `src/main/java/se/kth/ag2411/mapalgebra/Layer.java` (from `Legacy/Layer.java`) | Kept both legacy constructors and public fields. Replaced the silent positional ASCII-grid read with validated, case-insensitive header parsing, support for `xllcenter`/`yllcenter` converted to the legacy lower-left-corner origin, wrapped cell rows, dimensional/line-specific errors, and explicit UTF-8. Added `save(String, int)` for locale-independent configurable decimals; retained `save(String)` with six decimal places and stopped truncating fractional grid metadata. Exposed nodata-aware `getMin()`/`getMax()` (NaN for all-nodata rasters), safe all-nodata image scaling, deep-copy/blank helpers, and `sum` overloads. Updated `localSum` to validate origin and treat NaN as nodata. | Meet raster/ASCII-grid requirements while reusing the existing `Layer` implementation and preserving its API. |
| `src/main/java/se/kth/ag2411/mapalgebra/MapPanel.java` (from `Legacy/MapPanel.java`) | Preserved the legacy scaled-image painting and added a protected draw hook for subclasses. | Allow `RasterView` to add legends, markers, and map decorations while retaining the legacy Swing paint lifecycle. |
| `src/main/java/kth/gis5g/generator/CityGenerator.java` | New seeded Voronoi generator places seeds, assigns quantized heights, and rasterizes building and street cells into one output raster. | No legacy city/building-layout or Voronoi generator exists. |
| `src/main/java/kth/gis5g/generator/Raster.java` | New return type extends the imported legacy `Layer`, preserving its raster storage and exact generated dimensions; adapts imported layers while preserving grid origin and metadata. | Keeps the public API's `Raster` return type and allows legacy-reader imports to render in the city view. |
| `src/main/java/kth/gis5g/generator/CityParams.java` and `ProgressListener.java` | New immutable generation parameters and row-progress callback for the specified generator API. | Required by the feature API; no legacy equivalents exist. |
| `src/main/java/kth/gis5g/view/ColorRamp.java` | New height ramp with neutral-grey streets, yellow-to-red building heights, and transparent NoData. Raster rendering writes cached ARGB pixels. | Legacy `Layer.toImage` uses grayscale/red NoData and has no reusable ramp or legend. |
| `src/main/java/kth/gis5g/view/RasterView.java` | New interactive Swing view extends the adapted legacy `MapPanel`; adds cached overlays, markers, zoom, pan, cell callbacks, legend, scale bar, and north arrow. | Reuses the legacy Swing paint lifecycle while adding the requested raster interaction and map decorations. |
| `src/main/java/kth/gis5g/view/CellClickListener.java`, `CellHoverListener.java`, and `RasterDemo.java` | New callbacks and a runnable visual demo for the raster viewer. | Required view API and manual visual verification; no third-party code used. |
| `src/main/java/kth/gis5g/project/Project.java` | New in-memory, name-keyed registry for legacy `Layer` instances. | No legacy project or layer collection exists. |
| `src/main/java/kth/gis5g/ui/ToolPanel.java`, `GeneratorPanel.java`, and `MainFrame.java` | New Swing workbench; the generator runs in a `SwingWorker`, reports progress, and installs the result as the `city` project layer. | No reusable legacy tool-panel or application-frame model exists. The central map reuses `RasterView`, which extends legacy `MapPanel`. |
| `src/main/java/kth/gis5g/io/CityFileService.java` | Saves/loads the legacy ASCII grid, SWEREF99 TM WKT, and versioned CityParams Properties sidecar; converts imported `Layer` data to `Raster`. | Reuses the adapted legacy `Layer` reader/writer and the EPSG:3006 CRS definition above. |
| `src/main/java/se/kth/ag2411/mapalgebra/Layer.java#quantize(int, String)` | Added equal-width quantization over valid raster min/max, preserving Nodata and using one-based class IDs; constant valid rasters map to class 1. | The legacy class has no quantizer. This remains a generic map-algebra helper and is not used to construct city heights. |

`Legacy/Layer.java` remains unchanged as the read-only original. Changes in the imported copy are marked
with `// MODIFIED (generator project): ...` in source. Focused raster tests are in
`src/test/java/se/kth/ag2411/mapalgebra/LayerAsciiGridTest.java`; city generator tests are in
`src/test/java/kth/gis5g/generator/CityGeneratorTest.java`; file round-trip tests are in
`src/test/java/kth/gis5g/io/CityFileServiceTest.java`; UI tests are in
`src/test/java/kth/gis5g/ui/GeneratorPanelTest.java`; rendering tests are in
`src/test/java/kth/gis5g/view/ColorRampTest.java` and `src/test/java/kth/gis5g/view/RasterViewTest.java`.

Any future reused or adapted legacy file must add:

- What was changed.
- Why the change was necessary.
- Any newly recorded bug fix or behaviour deviation.
- The corresponding `// MODIFIED (generator project): <what and why>` marker in source.

## Coverage check

The legacy source table covers all seven Java files in `Legacy/`. Hash comparison
confirmed that the imported `Layer.java` and `MapPanel.java` are the adapted
copies documented above; `Ex03.java`, `Ex04.java`, `Network.java`, `Node.java`,
and `Arc.java` are unchanged copies. The only external data source currently
used is the EPSG:3006 CRS definition listed above; no external executable code
is used.
