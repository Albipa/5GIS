package kth.gis5g.project;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

import kth.gis5g.generator.CityParams;
import se.kth.ag2411.mapalgebra.Layer;

public final class Project {
    private final Map<String, Layer> layers = new LinkedHashMap<>();
    private CityParams cityParams;

    public synchronized void addLayer(String name, Layer layer) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Layer name must not be blank");
        }
        if (layer == null) {
            throw new IllegalArgumentException("Layer must not be null");
        }
        if ("city".equals(name)) {
            cityParams = null;
        }
        layers.put(name, layer);
    }

    public synchronized Layer getLayer(String name) {
        return layers.get(name);
    }

    public synchronized Map<String, Layer> getLayers() {
        return Collections.unmodifiableMap(new LinkedHashMap<>(layers));
    }

    public synchronized void setCityParams(CityParams cityParams) {
        this.cityParams = cityParams;
    }

    public synchronized Optional<CityParams> getCityParams() {
        return Optional.ofNullable(cityParams);
    }
}
