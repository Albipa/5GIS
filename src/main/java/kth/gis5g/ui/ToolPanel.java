package kth.gis5g.ui;

import javax.swing.JComponent;

import kth.gis5g.project.Project;
import kth.gis5g.view.RasterView;

public interface ToolPanel {
    String getName();

    JComponent getComponent();

    void bind(Project project, RasterView rasterView);
}
