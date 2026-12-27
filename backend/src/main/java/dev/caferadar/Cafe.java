package dev.caferadar;

import java.util.Map;

/** A cafe as last seen in OpenStreetMap. */
public class Cafe {
    final String id; // OSM "type/id"
    final String name;
    final double lat;
    final double lon;
    final Map<String, String> tags;

    Cafe(String id, String name, double lat, double lon, Map<String, String> tags) {
        this.id = id;
        this.name = name;
        this.lat = lat;
        this.lon = lon;
        this.tags = tags;
    }
}
