# Legacy Inventory

Status: the original `Legacy/` sources remain unchanged. The selected raster class is imported under `src/main/java` and extended there; details are recorded in `SOURCES.md`.

## Project integration build

The legacy sources were imported into the Maven layout, preserving their packages. The project build uses Java 25 and Spring Boot 3.5.7. `src/main/java/se/kth/ag2411/mapalgebra/Layer.java` has been extended for the ASCII-grid requirements; the original `Legacy/Layer.java` remains unchanged. See `SOURCES.md` for the adaptation log.

## 1. Build/runtime facts

| Item | Finding |
|---|---|
| Java source level | Java 25, configured by `pom.xml`. |
| Build tool | Maven, configured by `pom.xml`. |
| Dependencies | Spring Boot 3.5.7 starter and test dependencies; raster, generator, and Swing UI code use JDK APIs. |
| GUI toolkit | Swing/AWT. `Ex03` creates a `JFrame`/`JScrollPane`; `MapPanel` extends `JPanel` and draws a scaled `BufferedImage`. |
| Package names | Map-algebra code uses `se.kth.ag2411.mapalgebra`; network code uses `se.kth.ag2411.network`. |
| Entry points | `kth.gis5g.ui.MainFrame.main(String[])`, `se.kth.ag2411.Application.main(String[])`, legacy `Ex03`, `Ex04`, and `kth.gis5g.view.RasterDemo`. |
| Tests | JUnit 5 tests run by Maven Surefire. |
| Legacy location | Repository folder is named `Legacy/` (capital L). It is the documented source inventory for the user-level legacy location described by `agents.md`. |

### Entry-point usage

- `Ex03`: `localSum input1.asc input2.asc output.asc scale`
- `Ex03`: `focalVariety input.asc output.asc radius isSquare scale`
- `Ex03`: `zonalMinimum value.asc zone.asc output.asc scale`
- `Ex04`: `Ex04 input output`

## 2. Class inventory

### `Legacy/Layer.java`

- **Package:** `se.kth.ag2411.mapalgebra`
- **Purpose:** Core in-memory raster/grid, ASCII-grid I/O, map-algebra operations, and simple Swing rendering.
- **Public API summary:**
  - Fields: `name`, `nRows`, `nCols`, `origin[2]`, `resolution`, `values[][]`, `nullValue`.
  - Constructors: `Layer(String name, String fileName)` and `Layer(String name, int nRows, int nCols, double[] origin, double resolution, double nullValue)`.
  - Methods: `print()`, `save(String)`, `toImage()`, `toImage(double[])`, `localSum(Layer, String)`, `focalVariety(int, boolean, String)`, `zonalMinimum(Layer, String)`.
- **Quality notes:**
  - Constructor prints/catches every I/O or parse exception; an incomplete object can remain with zero/default fields instead of signaling failure.
  - Header parsing is positional and label-dependent: it assumes `ncols`, `nrows`, `xllcorner`, `yllcorner`, `cellsize`, and `NODATA_value` in exactly that order and exact substring offsets. Header-name variants and centre-coordinate headers are unsupported.
  - Data parsing assumes whitespace-separated values and exactly at least `nCols` values per row. A short row triggers a possibly uncaught `ArrayIndexOutOfBoundsException`; extra values are ignored.
  - The loop structure appears to read repeated blocks but is weakly scoped and does not validate EOF or grid completeness.
  - No Nodata sentinel is handled in header parsing beyond exact `double` equality. `NaN` is handled inconsistently in methods and image rendering.
  - Saving casts `origin[0]`, `origin[1]`, `resolution`, and `nullValue` to `int`. Thus legitimate fractional coordinate/extents, cell sizes, or nodata values are destroyed.
  - Saving and printing rely on `Double.toString`/`double` formatting rather than an explicit locale-neutral formatter. `Double.parseDouble` is dot-oriented; malformed locale input is not handled cleanly.
  - Row 0 is treated as array row 0 and image pixel row 0. This is top-row-first for the ESRI ASCII-style convention, but no row-convention or affine-coordinate helpers are exposed.
  - `origin` is documented only implicitly. The code does not distinguish `xllcorner`/`yllcorner` from centre variants or convert row/column to world coordinates.
  - `getMax()` and `getMin()` can return infinities for an entirely nodata raster, so `toImage()` may divide incorrectly or produce out-of-range grayscale values.
  - `toImage()` uses a red nodata representation and an inverted grayscale intensity (`value < max` gets brighter than lower values). This is implementation-specific and not a legend-aware renderer.
  - `toImage(double[])` uses `java.util.Random` independently on every call, producing non-deterministic colours and allocating no fixed palette/legend.
  - `localSum()` checks dimensions and exact resolution but not origin or coordinate bounds. It handles exact nodata and does not include them in the sum.
  - Resolution comparison uses exact `double` equality and should be a tolerance-based comparison.
  - `focalVariety()` treats radius as a block/Euclidean-neighbourhood distance, but does not validate negative radius and if a boundary is crossed it substitutes nodata, making the entire result nodata; border semantics are undocumented.
  - Nodata is propagated for a neighbourhood containing nodata. This is a policy choice rather than an explicit configurable rule.
  - `zonalMinimum()` exact-resolution/dimension checks are present, but it may dereference an absent minimum for a zone with no valid values or hit a null zone case; absent minimums should produce nodata explicitly.
  - `zonalMinimum()` zone identities are `double` keys, with exact equality and no support for labelled zones.
  - The neighbourhood builder has square/circle shape support, but no 8-neighbour, 4-neighbour, weighted, or general distance API.
  - Public fields and mutable arrays provide no encapsulation or validation.

### `Legacy/Ex03.java`

- **Package:** `se.kth.ag2411.mapalgebra`
- **Purpose:** Command-line entry point and presentation shell for local sum, focal variety, and zonal minimum operations.
- **Public API summary:** Public static `main(String[])`; no library API beyond that entry point.
- **Quality notes:**
  - Argument validation is operation-specific but exception paths (`Integer.parseInt`) are not caught.
  - Scale is only checked to be positive; image scale can be huge and cause memory/UI-size issues.
  - `layer2` is left non-null after `localSum`/`zonalMinimum`; the display and print logic is operation-sensitive only in intended ways.
  - Uses `JFrame.EXIT_ON_CLOSE`, blocking the application lifecycle and overwriting host application lifecycle in any embedding.
  - Creates one fixed window from the input/output names and rescaling, but has no reusable GUI model/controller.
  - No success/error result contract: failures print to stdout/stderr inconsistently and exit with normal process status.
  - Save occurs after print/output, and operation failure may still lead to a null dereference in `outLayer.save` only if `save` or print is reached with null.

### `Legacy/MapPanel.java`

- **Package:** `se.kth.ag2411.mapalgebra`
- **Purpose:** Swing component that scales and paints a `BufferedImage`.
- **Public API summary:** `MapPanel(BufferedImage image, int scale)` and public fields `image`, `scale`.
- **Quality notes:**
  - No pan, zoom, legend, click coordinate mapping, layers, projection, or redraw invalidation.
  - Uses nearest-neighbour rendering implicitly through `drawImage`; scaling is integer and antialiasing is not controlled.
  - No bounds checks for scale or image.
  - Image coordinate origin is Swing top-left; no world-coordinate or raster-origin conversion.
  - Public mutable fields and no property-change/invalidation support.

### Current application UI

- `kth.gis5g.project.Project` stores named legacy `Layer` instances, exposes immutable layer-map snapshots, and tracks optional original `CityParams` for the `city` layer; imported grids may not have them.
- `kth.gis5g.ui.ToolPanel` defines the application tool-panel contract; `GeneratorPanel` supplies grouped city parameters, presets, validation, and background generation.
- `kth.gis5g.ui.MainFrame` composes tool tabs, the central `RasterView`, a status/progress bar, and File/View/Help menus. It is a standalone Swing entry point and does not replace the Spring Boot `Application` entry point.
- `RasterView()` provides an empty state for the workbench before a generated city is available; generated results are installed through `setRaster`.
- `kth.gis5g.io.CityFileService` reuses the adapted legacy ASCII-grid reader/writer for city save/open and handles the projection and optional generator-properties sidecars.

### `Legacy/Network.java`

- **Package:** `se.kth.ag2411.network`
- **Purpose:** Load an undirected edge list into forward-star node/arc structures and print/save the network.
- **Public API summary:**
  - Fields: `name`, `nodeMap`.
  - Constructor: `Network(String name, String inputFileName)`.
  - Methods: `save(String)`, `printNodes()`, `printArcs()`.
- **Quality notes:**
  - Skips the first line unconditionally and starts reading at the second line, effectively assuming a one-line header followed by one or more CSV rows.
  - CSV parsing does not trim fields, validate columns, catch malformed values, or quote-parse CSV.
  - Exceptions are printed and construction continues with whatever partial `nodeMap` was built.
  - Node and arc values are public and mutable; no adjacency or graph invariant encapsulation.
  - `HashMap` iteration order is unspecified, making printed and saved output nondeterministic.
  - Save can emit forward and reverse arcs (as separate `a`/`b` records) and does not preserve one canonical undirected edge list.
  - Save strips the final `a`/`b` suffix with `substring` and writes `TLID + "," + a.name + "," + a.length`. Header and record shape are not clearly documented.
  - No validation for duplicate arcs, parallel edges, self-loops, negative/NaN lengths, or missing nodes.
  - Node coordinates are not represented. `Node.value` is initialized for algorithms but no shortest-path or distance method exists in this class.

### `Legacy/Node.java`

- **Package:** `se.kth.ag2411.network`
- **Purpose:** Named graph node containing a value and outgoing-arc list.
- **Public API summary:** Public `name`, `value`, `outArcs`; constructor `Node(String name)`.
- **Quality notes:**
  - `value` begins at `Double.POSITIVE_INFINITY`, suitable as an uninitialized shortest-distance marker but undocumented in code.
  - No coordinates, identifier validation, incoming-arc index, or immutability.
  - Public mutable fields and raw `LinkedList<Arc>` permit inconsistent graph state.

### `Legacy/Arc.java`

- **Package:** `se.kth.ag2411.network`
- **Purpose:** Directed weighted arc with name and tail/head node references.
- **Public API summary:** Public `name`, `tail`, `head`, `length`; constructor `Arc(String name, Node tail, Node head, double length)`.
- **Quality notes:**
  - No null/reference, finite-length, or negative-length validation.
  - Every undirected network edge is represented as two directed arcs, but this is not enforced.
  - Public mutable fields can create arc/node inconsistencies.

### `Legacy/Ex04.java`

- **Package:** `se.kth.ag2411.network`
- **Purpose:** Command-line entry point for loading a network and printing/saving it.
- **Public API summary:** Public static `main(String[])`; usage is exactly two arguments: input and output.
- **Quality notes:**
  - Does not catch malformed file or output I/O failures before `Network` methods run.
  - Prints nodes and arcs to stdout and then saves to a caller-supplied path.
  - No library API, status code, validation result, or GUI integration.

## 3. Plan-to-legacy mapping

| Planned item | Legacy coverage | Recommended action | Reason |
|---|---|---|---|
| Raster abstraction | **Partial**: `Layer` stores dimensions, origin, resolution, nodata and 2D doubles, but it has no separate Raster API or affine-coordinate abstraction. | **Extend/wrap**: copy or move `Layer` into `src` preserving package initially, then introduce a stable Raster interface/adapters before adding application logic. | Reuse the storage and grid convention, but remove or isolate current I/O bugs and add dimension, origin, nodata and affine invariants. |
| ASCII grid reader | **Partial**: `Layer(String, String)` reads ESRI-like header and rows. | **Extend**: reuse parsing intent under a dedicated reader with robust headers, strict validation, Nodata, and error results. | Header/EOF/parsing and exception behavior are unsafe; the legacy constructor should not own I/O exceptions. |
| ASCII grid writer | **Partial**: `Layer.save(String)` writes a grid, but destroys fractional fields by casting to `int`. | **Extend**: reuse format shape and add locale-neutral decimal output plus explicit nodata writing. | Preserve compatibility, but fix/replace the lossy writer behavior in a minimal adapted copy. |
| Project/layer container | **Not at all**: no project, layer-list, active-layer, or document model exists. `Ex03` uses local variables and `Layer` objects only. | **Replace/new beside legacy**: create a project/layer container under an application package. | No suitable container exists in legacy code; no reason to force `Layer` into project ownership. |
| Cellwise sum/map algebra | **Full for basic sum**: `Layer.localSum` performs same-size/same-resolution cellwise sum with exact nodata propagation. | **Reuse/extend**: adapt `localSum` first; wrap with validation for origin/resolution/origin compatibility and nodata/NaN policy. | It directly implements the required operation and is the best starting point. |
| Focal variety/neighbourhood | **Partial**: `Layer.focalVariety` and private neighbourhood builder implement square/circular radius searches. | **Extend**: preserve method and shape semantics while validating radius and adding 4/8/weighted or configurable neighbourhood support. | Directly reusable for circle/square variety, but public API and border/nodata semantics are incomplete. |
| Zonal minimum | **Partial**: `Layer.zonalMinimum` implements zone grouping and minimums. | **Extend**: reuse minimally and repair zone/minimum/nodata edge cases. | Core algorithm exists, but a zone with no valid value can cause an invalid result or unboxing issue. |
| Cellwise map-algebra framework | **Partial**: only three named methods in `Layer`; no general expression or operator framework. | **Wrap/extend**: implement general modern operations using `Layer` as the base or adapter. | Reuse existing operations, but do not copy CLI logic into application domain classes. |
| City/building layout | **Not at all**: `Layer` stores raster cells but has no city or building-footprint generator. | **New algorithm using one legacy `Layer` grid** | Assign cells to seeded Voronoi blocks, draw street bands around exact Voronoi edges, and store one quantized height per non-empty block. Zero represents streets/open ground; generated cells do not use Nodata. |
| Quantization | **Not at all in original legacy code**; the imported `Layer` now has `quantize(int, String)`. | **Extend imported `Layer`**. | Equal-width quantization is new; it reuses legacy-derived Nodata-aware extrema and blank-grid helpers. |
| Smoothing | **Not at all**: `focalVariety` counts distinct neighborhood values and is not a mean/median smoother. | **Do not repurpose focal variety**; add a separate operation only if required. | No suitable legacy smoothing operation exists. |
| Colour/legend rendering | **Partial**: legacy `Layer.toImage` and `toImage(double[])` produce grayscale/random categorical images; new `ColorRamp` provides city heights, neutral streets, and transparent Nodata. | **Extend/wrap**: retain `BufferedImage` integration with a deterministic ramp and legend. | The legacy palette has no range legend; city rendering is implemented separately to preserve old behavior. |
| Swing map view/components | **Extended**: imported `MapPanel` retains scaled image drawing and provides an overridable paint hook; `RasterView` adds pan, cursor-anchored zoom, callbacks, markers, overlays, scale bar, and north arrow. | **Reuse by extension**: `RasterView` subclasses `MapPanel`. | Keeps the existing Swing component and paint lifecycle while adding city-specific interaction. |
| Network/graph container | **Partial**: `Network`, `Node`, and `Arc` represent a weighted undirected edge list through bidirectional arcs. | **Reuse/extend**: adapt if the project needs network graph algorithms. | Useful graph data structure; lacks coordinates, distances, robust I/O, and graph invariants. |
| Shortest-distance/distance algorithm | **Not at all**: `Node.value` is prepared for it, but no distance algorithm exists. | **Replace/new beside legacy**: implement a Dijkstra/shortest-path service using adapted `Network`, `Node`, and `Arc`. | The state is present, but the algorithm and API are absent. |
| Viewshed-like algorithm | **Not at all**: no line-of-sight or elevation/raster visibility logic exists. | **Replace/new**: no suitable legacy implementation exists. | Only `focalVariety` and generic neighbourhood concepts can inform neighbourhood traversal. |
| Project map/coordinate transformation | **Not at all**: legacy stores origin/resolution only, with no affine transform or coordinate service. | **Replace/new**: add a coordinate utility/model beside/adapted to legacy. | Required for map UI and GIS operations and absent from legacy. |
| 5G tower planning | **Not at all**: README identifies the application, but no legacy coverage exists. | **Replace/new**: create new application/domain services after the raster and project foundations. | No tower, coverage, or optimization implementation exists. |

## 4. Conflicts and recommendations

| Conflict | Legacy convention | `AGENTS.md` convention | Recommendation |
|---|---|---|---|
| Folder/package capitalization | Source files are in `Legacy/`; Windows is case-insensitive, but repository filenames may migrate to a case-sensitive host. | `agents.md` refers to `/legacy` for read-only exercise code. | Create `legacy/` in documentation references; track the actual checkout as `Legacy/` unless a rename is explicitly approved. |
| Package names | `se.kth.ag2411.mapalgebra` and `se.kth.ag2411.network`. | The city-generator API explicitly requests `kth.gis5g.generator`. | Keep legacy classes in their original packages and implement the requested generator package as an adapter over legacy `Layer`. |
| Java/build setup | No manifest/build file. Legacy source appears older/simple Java. | Legacy conventions take precedence unless demonstrably wrong. | Add one explicit build file and Java level only during implementation planning; do not assume a level from conventions or README. |
| Modification policy | Legacy comments and code have some exercise annotations, but no modification markers. | Every modification must add `// MODIFIED (generator project): <what and why>` and keep signatures where possible. | When copying/adapting, mark every changed line or tightly scoped method block while retaining public signatures. |
| Source traceability | No source/license metadata accompanies files. | `SOURCES.md` must list originals, changes, and external sources/licences. | Keep this inventory and `SOURCES.md`; mark course origin as known and licence as unspecified until verified. |
| Raster API | `Layer` is public fields plus a single broad class. | Legacy conventions have priority and reuse is preferred. | Preserve public fields/signatures initially via an adapter or subclass where practical; migrate internals later through compatibility methods. |
| Row/coordinate convention | Rows are array row-major, top row first; origin has only `[x, y]` and save uses corner headers. | No conflicting convention is specified. | Document row 0/top-left semantics and add explicit affine conversion; do not silently switch to a different convention. |
| Nodata | Exact sentinel equality and ad hoc `NaN` handling. | No conflicting convention is specified. | Centralize nodata/NaN handling in a small utility/adaptor and carry the legacy sentinel in copied classes. |
| Locale | Native `Double.parseDouble`/`Double.toString` style and integer casting in save. | No conflicting convention is specified. | Add explicit dot-decimal, locale-neutral I/O, but keep this as a minimal bug fix with inventory/source documentation. |
| GUI threading/lifecycle | Legacy examples create a `JFrame` directly and use `EXIT_ON_CLOSE`. | No conflicting convention is specified. | Keep legacy entry points intact; the new `MainFrame` uses the adapted `RasterView` and runs UI setup on the Swing event dispatch thread. |
| Network I/O | Hard-coded header skip and comma parsing. | No conflicting convention is specified. | Keep only graph classes as adapters initially; replace I/O with validated CSV/network I/O under the application package.

## 5. Proposed project layout

```text
legacy/
  (read-only original exercise sources)

src/
  se/
    kth/
      ag2411/
        mapalgebra/
          Layer.java             # minimal adapted copy initially
          MapPanel.java          # adapted low-level Swing component
          Ex03.java              # retained only for exercising legacy CLI behaviour
        network/
          Network.java
          Node.java
          Arc.java
          Ex04.java

  # New application code beside, not replacing, legacy packages
  <application-or-modern-package>/
    raster/
      Raster.java / RasterData.java
    io/
      AsciiGridReader.java
      AsciiGridWriter.java
    project/
      Project.java
      LayerContainer.java
    algebra/
      LocalSumOperation.java
      FocalOperation.java
      ZonalOperation.java
    rendering/
      RasterRenderer.java
      Legend.java
    ui/
      MapView.java
      ProjectView.java
    network/
      DistanceService.java
    analysis/
      ViewshedService.java

docs/
  LEGACY_INVENTORY.md
  SOURCES.md

test/
  (JDK test framework to be selected later)
```

Recommended integration policy:

1. Keep legacy files untouched in `Legacy/` as read-only references.
2. Copy only the selected equivalent to `src/` at implementation time.
3. Preserve the legacy package for copied classes until a verified migration point.
4. Mark copied or adapted methods with `// MODIFIED (generator project): <what and why>`.
5. Put new abstractions (project model, robust ASCII I/O, coordinate transform, deterministic rendering, distance/viewshed algorithms) in separate modern packages.
6. Add tests around copied behavior before changes, where practical, and preserve legacy tests if added later.
