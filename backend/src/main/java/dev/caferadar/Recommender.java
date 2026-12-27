package dev.caferadar;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;

/** Scores cafes against the answers. A missing OSM tag counts as unknown: no bonus, no penalty. */
final class Recommender {
    enum Need { WORK, CHAT, QUICK, RELAX }
    enum Seating { ANY, INDOOR, OUTDOOR }

    /** What to eat or drink, as values of OSM's "cuisine" tag. */
    enum Craving {
        ANY(null),
        COFFEE("Known for coffee", "coffee_shop", "coffee"),
        TEA("Serves tea", "tea", "bubble_tea"),
        SWEET("Sweet treats", "cake", "dessert", "pastry", "ice_cream", "crepe", "donut"),
        BRUNCH("Breakfast or brunch", "breakfast", "brunch"),
        BITE("Something savoury", "sandwich", "salad", "bagel", "regional", "burger");

        final String reason;
        final List<String> cuisines;

        Craving(String reason, String... cuisines) {
            this.reason = reason;
            this.cuisines = List.of(cuisines);
        }
    }

    enum Smoking { ANY, SMOKE_FREE, SMOKER }

    record Answers(Need need, Seating seating, Craving craving, Smoking smoking, boolean wheelchair,
                   boolean vegetarian, boolean vegan, boolean wifi, boolean toilets,
                   boolean airConditioning, boolean dogs) {}

    record Recommendation(String name, double lat, double lon, int distanceMeters,
                          String address, String openingHours, List<String> reasons) {}

    private record Scored(double score, Recommendation rec) {}

    static List<Recommendation> rank(List<Cafe> cafes, Answers a, double lat, double lon, int radius) {
        var scored = new ArrayList<Scored>();
        for (var c : cafes) {
            int distance = (int) Math.round(meters(lat, lon, c.lat, c.lon));
            if (distance > radius || ruledOut(c, a)) continue;
            var reasons = new LinkedHashSet<String>(); // an extra can repeat a need's reason
            switch (a.need()) {
                case WORK -> {
                    if (has(c, "internet_access", "wlan", "yes")) reasons.add("Has Wi-Fi");
                    if (has(c, "indoor_seating", "yes")) reasons.add("Indoor seating");
                }
                case CHAT -> {
                    if (has(c, "indoor_seating", "yes")) reasons.add("Indoor seating");
                    if (has(c, "outdoor_seating", "yes")) reasons.add("Outdoor seating");
                }
                case QUICK -> {
                    if (has(c, "takeaway", "yes", "only")) reasons.add("Does takeaway");
                }
                case RELAX -> {
                    if (has(c, "outdoor_seating", "yes")) reasons.add("Outdoor seating");
                    if (has(c, "smoking", "no")) reasons.add("Smoke-free");
                }
            }
            if (a.seating() == Seating.INDOOR && has(c, "indoor_seating", "yes")) reasons.add("Indoor, as you asked");
            if (a.seating() == Seating.OUTDOOR && has(c, "outdoor_seating", "yes")) reasons.add("Outdoor, as you asked");
            if (servesCraving(c, a.craving())) reasons.add(a.craving().reason);
            if (a.smoking() == Smoking.SMOKE_FREE && has(c, "smoking", "no")) reasons.add("Smoke-free");
            if (a.smoking() == Smoking.SMOKER && has(c, "smoking", "yes", "outside", "separated", "isolated")) reasons.add("Smoking allowed");
            if (a.vegan() && has(c, "diet:vegan", "yes", "only")) reasons.add("Vegan options");
            if (a.wifi() && has(c, "internet_access", "wlan", "yes")) reasons.add("Has Wi-Fi");
            if (a.toilets() && has(c, "toilets", "yes")) reasons.add("Has toilets");
            if (a.airConditioning() && has(c, "air_conditioning", "yes")) reasons.add("Air conditioning");
            if (a.dogs() && has(c, "dog", "yes", "leashed", "outside")) reasons.add("Dog friendly");
            if (a.wheelchair() && has(c, "wheelchair", "yes")) reasons.add("Wheelchair accessible");
            if (a.vegetarian() && has(c, "diet:vegetarian", "yes", "only")) reasons.add("Vegetarian options");

            // for a quick coffee closeness matters most
            double distanceWeight = a.need() == Need.QUICK ? 3 : 1;
            double score = reasons.size() - distanceWeight * distance / radius;
            if (a.wheelchair() && !has(c, "wheelchair", "yes")) reasons.add("Wheelchair access not confirmed");
            scored.add(new Scored(score, new Recommendation(c.name, c.lat, c.lon, distance,
                    address(c), c.tags.get("opening_hours"), List.copyOf(reasons))));
        }
        return scored.stream().sorted(Comparator.comparingDouble(Scored::score).reversed())
                .limit(5).map(Scored::rec).toList();
    }

    /** A requested feature the cafe is explicitly tagged as not having. */
    private static boolean ruledOut(Cafe c, Answers a) {
        return a.wheelchair() && has(c, "wheelchair", "no")
                || a.vegan() && has(c, "diet:vegan", "no")
                || a.wifi() && has(c, "internet_access", "no")
                || a.toilets() && has(c, "toilets", "no")
                || a.airConditioning() && has(c, "air_conditioning", "no")
                || a.dogs() && has(c, "dog", "no")
                || a.smoking() == Smoking.SMOKER && has(c, "smoking", "no")
                || a.vegetarian() && has(c, "diet:vegetarian", "no")
                || a.seating() == Seating.INDOOR && has(c, "indoor_seating", "no")
                || a.seating() == Seating.OUTDOOR && has(c, "outdoor_seating", "no");
    }

    private static boolean has(Cafe c, String key, String... values) {
        var v = c.tags.get(key);
        return v != null && List.of(values).contains(v);
    }

    private static boolean servesCraving(Cafe c, Craving craving) {
        var cuisine = c.tags.get("cuisine"); // may list several: "coffee_shop;breakfast"
        return cuisine != null && Arrays.stream(cuisine.split(";")).map(String::trim).anyMatch(craving.cuisines::contains);
    }

    private static String address(Cafe c) {
        var street = c.tags.get("addr:street");
        if (street == null) return null;
        var number = c.tags.get("addr:housenumber");
        return number == null ? street : number + " " + street;
    }

    /** Haversine distance. */
    static double meters(double lat1, double lon1, double lat2, double lon2) {
        double dLat = Math.toRadians(lat2 - lat1), dLon = Math.toRadians(lon2 - lon1);
        double h = Math.pow(Math.sin(dLat / 2), 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2)) * Math.pow(Math.sin(dLon / 2), 2);
        return 2 * 6_371_000 * Math.asin(Math.sqrt(h));
    }
}
