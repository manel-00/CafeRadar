package dev.caferadar;

import static org.junit.jupiter.api.Assertions.*;

import dev.caferadar.Recommender.*;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

// Neon is switched off so tests never touch the real database in neon.properties
@SpringBootTest(properties = {"overpass.url=http://localhost:1", "spring.datasource.url="})
class CafeRadarTests {
    @Autowired CafeCache cache;
    @Autowired CafeSource source;

    final Cafe near = new Cafe("node/1", "Near", 36.8001, 10.18, Map.of());
    final Cafe wifi = new Cafe("node/2", "Wifi", 36.803, 10.18, Map.of("internet_access", "wlan"));

    static Answers answers(Craving craving, boolean wheelchairAndWifi) {
        return new Answers(Need.WORK, Seating.ANY, craving, Smoking.ANY, wheelchairAndWifi,
                false, false, false, false, false, false);
    }

    @Test
    void cravingMatchesOneOfSeveralCuisinesWithoutDuplicateReasons() {
        var cafe = new Cafe("node/5", "Brew", 36.8, 10.18, Map.of("cuisine", "breakfast; coffee_shop", "internet_access", "wlan"));
        var all = new Answers(Need.WORK, Seating.ANY, Craving.COFFEE, Smoking.ANY, false,
                false, false, true, false, false, false);
        var result = Recommender.rank(List.of(cafe), all, 36.8, 10.18, 1000);
        assertEquals(List.of("Has Wi-Fi", "Known for coffee"), result.get(0).reasons());
    }

    @Test
    void matchingCafeBeatsCloserOneAndRadiusIsRespected() {
        var far = new Cafe("node/3", "Far", 36.9, 10.18, Map.of("internet_access", "wlan"));
        var result = Recommender.rank(List.of(near, wifi, far),
                answers(Craving.ANY, false), 36.8, 10.18, 1000);
        assertEquals(List.of("Wifi", "Near"), result.stream().map(Recommendation::name).toList());
        assertEquals(List.of("Has Wi-Fi"), result.get(0).reasons());
    }

    @Test
    void explicitNoIsExcludedButUnknownStays() {
        var no = new Cafe("node/4", "No", 36.8, 10.18, Map.of("wheelchair", "no"));
        var result = Recommender.rank(List.of(no, near),
                answers(Craving.ANY, true), 36.8, 10.18, 1000);
        assertEquals(List.of("Near"), result.stream().map(Recommendation::name).toList());
        assertEquals(List.of("Wheelchair access not confirmed"), result.get(0).reasons());
    }

    @Test
    void fallsBackToCachedCafesWhenOverpassIsDown() {
        cache.save(List.of(wifi));
        var cafes = source.near(36.8, 10.18, 1000);
        assertEquals("wlan", cafes.get(0).tags.get("internet_access"));
    }
}
