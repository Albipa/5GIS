# Extending the workbench with a tool

Tools are Swing panels that implement `ToolPanel`. `MainFrame.addToolPanel`
binds a panel to the shared `Project` and `RasterView`, then adds it as a tab.
Add the new panel from the `MainFrame` constructor (or another controlled
registration point) to make it available in the workbench.

## Minimal panel

```java
public final class ExampleToolPanel extends JPanel implements ToolPanel {
    private Project project;
    private RasterView rasterView;

    @Override
    public String getName() {
        return "Example";
    }

    @Override
    public JComponent getComponent() {
        return this;
    }

    @Override
    public void bind(Project project, RasterView rasterView) {
        this.project = project;
        this.rasterView = rasterView;
    }
}
```

Provide a constructor that builds the controls and layout before registration.
`bind` is called by `MainFrame.addToolPanel`; reject or handle missing required
dependencies clearly. Keep Swing component updates on the event dispatch
thread. Run expensive calculations in a `SwingWorker`, then install the result
from its `done()` method, as `GeneratorPanel` does.

## Read the `city` layer

The shared project stores layers by name. `getLayer` returns the legacy
`Layer`, or `null` if the city has not been generated/opened yet.

```java
Layer city = project.getLayer("city");
if (city == null) {
    // Show an inline message or disable the operation.
    return;
}
```

The city grid uses `0` for streets/open ground and positive values for
building heights. Check `Double.isNaN(value)` and the layer's `nullValue` when
working with imported data, since an imported raster may contain Nodata.

## Add a result layer

Create results on the city grid so row, column, origin, resolution, and
dimensions remain aligned. For example:

```java
Layer city = project.getLayer("city");
if (city == null) {
    return;
}
Layer result = Layer.blankLike(city, "coverage");
// Fill result.values[row][col] with the operation's output.
project.addLayer("coverage", result);
```

`Project.addLayer(name, layer)` stores or replaces the named layer. To display
the result instead of the current primary city raster, convert it and set it as
the view raster:

```java
rasterView.setRaster(Raster.fromLayer(result));
rasterView.fitToView();
```

To keep the city as the base and draw the result as a semi-transparent overlay,
use `RasterView.OverlayLayer` and `setOverlays`:

```java
rasterView.setOverlays(List.of(
        new RasterView.OverlayLayer(result, new Color(40, 120, 240), 0.45f)));
```

Overlay layers must exactly match the displayed city's dimensions, resolution,
and origin. `setOverlays` replaces the current overlay list; pass the complete
list you want displayed. `RasterView` renders overlays when they are set, so
large overlays can take noticeable time.

## Respond to cell clicks

`RasterView.setCellClickListener` receives zero-based raster `row` and `col`.
The callback runs on the Swing event dispatch thread and the setter installs a
single listener, replacing any previous one:

```java
@Override
public void bind(Project project, RasterView rasterView) {
    this.project = project;
    this.rasterView = rasterView;
    rasterView.setCellClickListener((row, col) -> {
        Layer city = project.getLayer("city");
        if (city == null) {
            return;
        }
        double value = city.values[row][col];
        // Update this panel's Swing controls using the selected cell.
    });
}
```

If multiple tools need cell clicks, do not let each tool install a listener at
bind time: later bindings replace earlier listeners. Route clicks through one
active-tool dispatcher, or install the listener when the relevant tool becomes
active. Keep expensive click-triggered analysis off the EDT and return UI
updates to it.
