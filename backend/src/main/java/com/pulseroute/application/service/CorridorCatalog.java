package com.pulseroute.application.service;

import java.util.List;
import java.util.Map;

/**
 * Deterministic Iranian logistics corridor definitions (100% offline).
 */
public final class CorridorCatalog {

    public record Corridor(
            String fromCode,
            String toCode,
            double distanceKm,
            double transitHours,
            long costPerCartonToman
    ) {}

    public static final List<Corridor> CORRIDORS = List.of(
            new Corridor("SMN", "MSH", 675.0, 9.5, 4000L),
            new Corridor("THR", "MSH", 895.0, 11.5, 6000L),
            new Corridor("THR-DC", "MSH", 910.0, 12.0, 6200L),
            new Corridor("THR-DC", "THR", 35.0, 1.2, 1200L),
            new Corridor("THR-DC", "SMN", 225.0, 3.5, 2200L),
            new Corridor("THR-DC", "QOM", 145.0, 2.2, 1800L),
            new Corridor("THR-DC", "ISF", 440.0, 6.0, 3400L),
            new Corridor("THR-DC", "TBZ", 630.0, 8.5, 4600L),
            new Corridor("THR-DC", "RSH", 330.0, 5.0, 2900L),
            new Corridor("THR-DC", "KSH", 520.0, 7.2, 3900L),
            new Corridor("QOM", "ISF", 285.0, 4.0, 2500L),
            new Corridor("ISF", "SHZ", 485.0, 6.5, 3600L),
            new Corridor("ISF", "YZD", 315.0, 4.5, 2700L),
            new Corridor("YZD", "KRM", 365.0, 5.0, 3000L),
            new Corridor("YZD", "MSH", 880.0, 12.5, 6800L),
            new Corridor("ISF", "AHW", 560.0, 8.0, 4300L),
            new Corridor("KSH", "AHW", 460.0, 6.8, 3700L),
            new Corridor("SHZ", "KRM", 565.0, 7.8, 4200L)
    );

    private static final Map<String, Corridor> LOOKUP;

    static {
        java.util.HashMap<String, Corridor> map = new java.util.HashMap<>();
        for (Corridor c : CORRIDORS) {
            map.put(c.fromCode() + "->" + c.toCode(), c);
            map.put(c.toCode() + "->" + c.fromCode(),
                    new Corridor(c.toCode(), c.fromCode(), c.distanceKm(), c.transitHours(), c.costPerCartonToman()));
        }
        LOOKUP = Map.copyOf(map);
    }

    private CorridorCatalog() {
    }

    public static Corridor findOrEstimate(String fromCode, String toCode, double fromLat, double fromLon, double toLat, double toLon) {
        Corridor exact = LOOKUP.get(fromCode + "->" + toCode);
        if (exact != null) {
            return exact;
        }
        double km = Math.max(50.0, Math.round(haversineKm(fromLat, fromLon, toLat, toLon) * 1.25));
        double hours = Math.round((km / 72.0) * 10.0) / 10.0;
        long costPerCarton = Math.max(1800L, Math.round(km * 6.8 / 100.0) * 100L);
        return new Corridor(fromCode, toCode, km, hours, costPerCarton);
    }

    public static double haversineKm(double lat1, double lon1, double lat2, double lon2) {
        double r = 6371.0;
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        return r * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
    }
}
