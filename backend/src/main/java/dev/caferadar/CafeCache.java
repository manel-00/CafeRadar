package dev.caferadar;

import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * Cafes seen before, so we can still answer when Overpass is down.
 * Stored in Neon over its HTTPS SQL API (works where port 5432 is blocked); in memory if Neon is not configured.
 */
@Service
public class CafeCache {
    private static final JsonMapper JSON = JsonMapper.shared();
    private static final String CREATE =
            "create table if not exists cafe (id text primary key, name text not null, "
                    + "lat double precision not null, lon double precision not null, tags text not null)";
    private static final String UPSERT =
            "insert into cafe (id, name, lat, lon, tags) "
                    + "select * from json_to_recordset($1::json) "
                    + "as t(id text, name text, lat double precision, lon double precision, tags text) "
                    + "on conflict (id) do update set name = excluded.name, lat = excluded.lat, "
                    + "lon = excluded.lon, tags = excluded.tags";
    private static final String SELECT =
            "select id, name, lat, lon, tags from cafe where lat between $1 and $2 and lon between $3 and $4";

    record Query(String query, List<Object> params) {}
    record Row(String id, String name, double lat, double lon, String tags) {}
    record Result(List<Row> rows) {}
    record Batch(List<Result> results) {}

    private final Map<String, Cafe> memory = new ConcurrentHashMap<>();
    private final RestClient neon; // null when Neon is not configured

    CafeCache(@Value("${spring.datasource.url:}") String jdbcUrl,
              @Value("${spring.datasource.username:}") String user,
              @Value("${spring.datasource.password:}") String password,
              @Value("${neon.endpoint:}") String endpoint) {
        if (jdbcUrl.isBlank()) {
            neon = null;
            return;
        }
        var db = URI.create(jdbcUrl.replaceFirst("^jdbc:", ""));
        var connection = "postgresql://" + encode(user) + ":" + encode(password) + "@" + db.getHost()
                + db.getPath() + "?sslmode=require";
        neon = RestClient.builder()
                .baseUrl(endpoint.isBlank() ? "https://" + db.getHost() + "/sql" : endpoint)
                .defaultHeader("Neon-Connection-String", connection)
                .defaultHeader("Neon-Raw-Text-Output", "true")
                .build();
    }

    void save(List<Cafe> cafes) {
        if (neon == null) {
            cafes.forEach(c -> memory.put(c.id, c));
            return;
        }
        if (cafes.isEmpty()) return;
        var rows = cafes.stream()
                .map(c -> new Row(c.id, c.name, c.lat, c.lon, JSON.writeValueAsString(c.tags))).toList();
        post(Map.of("queries", List.of(
                new Query(CREATE, List.of()),
                new Query(UPSERT, List.of(JSON.writeValueAsString(rows))))), Batch.class);
    }

    List<Cafe> within(double minLat, double maxLat, double minLon, double maxLon) {
        if (neon == null) {
            return memory.values().stream()
                    .filter(c -> c.lat >= minLat && c.lat <= maxLat && c.lon >= minLon && c.lon <= maxLon)
                    .toList();
        }
        return post(new Query(SELECT, List.of(minLat, maxLat, minLon, maxLon)), Result.class).rows().stream()
                .map(r -> new Cafe(r.id(), r.name(), r.lat(), r.lon(),
                        JSON.readValue(r.tags(), new TypeReference<Map<String, String>>() {})))
                .toList();
    }

    private <T> T post(Object body, Class<T> type) {
        return neon.post().contentType(MediaType.APPLICATION_JSON).body(body).retrieve().body(type);
    }

    private static String encode(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8).replace("+", "%20");
    }
}
