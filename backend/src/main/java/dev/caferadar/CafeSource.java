package dev.caferadar;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Service
public class CafeSource {
    private static final Logger log = LoggerFactory.getLogger(CafeSource.class);

    record Overpass(List<Element> elements, String remark) {}
    record Element(String type, long id, Double lat, Double lon, Point center, Map<String, String> tags) {}
    record Point(double lat, double lon) {}

    private final CafeCache cache;
    private final RestClient http;

    CafeSource(CafeCache cache, @Value("${overpass.url}") String url) {
        this.cache = cache;
        var factory = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build());
        factory.setReadTimeout(Duration.ofSeconds(30));
        this.http = RestClient.builder().requestFactory(factory).baseUrl(url)
                .defaultHeader("User-Agent", "cafe-radar/0.1").build();
    }

    /** Live OpenStreetMap data, or the cached copy if Overpass fails. */
    List<Cafe> near(double lat, double lon, int radius) {
        try {
            var cafes = fetch(lat, lon, radius);
            save(cafes);
            return cafes;
        } catch (RestClientException e) {
            log.warn("Overpass failed: {}", e.getMessage());
            double dLat = radius / 111_000.0;
            double dLon = dLat / Math.max(0.01, Math.cos(Math.toRadians(lat)));
            List<Cafe> cached = List.of();
            try {
                cached = cache.within(lat - dLat, lat + dLat, lon - dLon, lon + dLon);
            } catch (RuntimeException cacheError) {
                log.warn("Could not read cached cafes: {}", cacheError.getMessage());
            }
            if (cached.isEmpty()) throw e;
            return cached;
        }
    }

    /** A failed cache write must not lose a good answer. */
    private void save(List<Cafe> cafes) {
        try {
            cache.save(cafes);
        } catch (RuntimeException e) {
            log.warn("Could not cache cafes: {}", e.getMessage());
        }
    }

    private List<Cafe> fetch(double lat, double lon, int radius) {
        var form = new LinkedMultiValueMap<String, String>();
        form.add("data", String.format(Locale.ROOT,
                "[out:json][timeout:25];nwr(around:%d,%f,%f)[amenity=cafe][name];out tags center;", radius, lat, lon));
        var body = http.post().contentType(MediaType.APPLICATION_FORM_URLENCODED).body(form)
                .retrieve().body(Overpass.class);
        // Overpass reports server-side timeouts as 200 + "remark"
        if (body == null || body.elements() == null || body.remark() != null) {
            throw new RestClientException("Overpass returned an incomplete answer");
        }
        return body.elements().stream().map(e -> new Cafe(
                e.type() + "/" + e.id(), e.tags().get("name"),
                e.center() != null ? e.center().lat() : e.lat(),
                e.center() != null ? e.center().lon() : e.lon(),
                e.tags())).toList();
    }

}
