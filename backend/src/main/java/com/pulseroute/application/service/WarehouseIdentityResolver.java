package com.pulseroute.application.service;

import com.pulseroute.infrastructure.persistence.entity.Warehouse;
import com.pulseroute.infrastructure.persistence.repository.WarehouseRepository;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.regex.Pattern;

@Service
public class WarehouseIdentityResolver {

    private static final Pattern DIACRITICS = Pattern.compile("[\\u064B-\\u065F\\u0670]");
    private static final Pattern ZERO_WIDTH = Pattern.compile("[\\u200C\\u200D\\u200E\\u200F]");
    private static final Pattern MULTI_SPACE = Pattern.compile("\\s+");
    private static final Pattern PERSIAN_PUNCT = Pattern.compile("[.,;:!?()\\[\\]{}\"'«»،؛؟]");

    private final WarehouseRepository warehouseRepository;

    public WarehouseIdentityResolver(WarehouseRepository warehouseRepository) {
        this.warehouseRepository = warehouseRepository;
    }

    public static String normalizeText(String input) {
        if (input == null) {
            return "";
        }
        String s = input
                .replace('\u064A', '\u06CC') // Arabic Yeh -> Persian Yeh
                .replace('\u0643', '\u06A9') // Arabic Kaf -> Persian Kaf
                .replace('\u0622', '\u0627') // Alef Madda -> Alef
                .replace('\u0625', '\u0627') // Alef Hamza Below -> Alef
                .replace('\u0623', '\u0627') // Alef Hamza Above -> Alef
                .replace('\u0671', '\u0627'); // Alef Wasla -> Alef
        s = DIACRITICS.matcher(s).replaceAll("");
        s = ZERO_WIDTH.matcher(s).replaceAll(" ");
        s = s.toLowerCase(Locale.ROOT);
        s = MULTI_SPACE.matcher(s).replaceAll(" ").trim();
        return s;
    }

    public List<String> resolveReference(String reference) {
        if (reference == null || reference.isBlank()) {
            return List.of();
        }
        List<Warehouse> warehouses = warehouseRepository.findAll();
        return resolveReference(reference, warehouses);
    }

    public List<String> resolveReference(String reference, List<Warehouse> warehouses) {
        String norm = normalizeText(PERSIAN_PUNCT.matcher(reference).replaceAll(" "));
        if (norm.isEmpty()) {
            return List.of();
        }
        // 1. Exact warehouse code match
        for (Warehouse wh : warehouses) {
            if (normalizeText(wh.getCode()).equals(norm)) {
                return List.of(wh.getCode());
            }
        }
        // 2. Exact warehouse name match (EN or FA)
        for (Warehouse wh : warehouses) {
            if (normalizeText(wh.getNameEn()).equals(norm) || normalizeText(wh.getNameFa()).equals(norm)) {
                return List.of(wh.getCode());
            }
        }
        // 3. Exact city match (EN or FA) -> ALL warehouses in that city
        Set<String> cityMatches = new TreeSet<>();
        for (Warehouse wh : warehouses) {
            if (normalizeText(wh.getCityEn()).equals(norm) || normalizeText(wh.getCityFa()).equals(norm)) {
                cityMatches.add(wh.getCode());
            }
        }
        if (!cityMatches.isEmpty()) {
            return new ArrayList<>(cityMatches);
        }
        return List.of();
    }

    public List<String> resolveAllReferences(Collection<String> references) {
        List<Warehouse> warehouses = warehouseRepository.findAll();
        Set<String> resolved = new TreeSet<>();
        for (String ref : references) {
            resolved.addAll(resolveReference(ref, warehouses));
        }
        return new ArrayList<>(resolved);
    }

    public List<String> extractMentionedWarehouseCodes(String text) {
        if (text == null || text.isBlank()) {
            return List.of();
        }
        List<Warehouse> warehouses = warehouseRepository.findAll();
        String normText = " " + normalizeText(PERSIAN_PUNCT.matcher(text).replaceAll(" ")) + " ";
        Set<String> matched = new TreeSet<>();

        // Match exact warehouse codes with token boundaries (longer codes first to keep THR-DC distinct from THR)
        List<Warehouse> byCodeLen = new ArrayList<>(warehouses);
        byCodeLen.sort((a, b) -> Integer.compare(b.getCode().length(), a.getCode().length()));
        for (Warehouse wh : byCodeLen) {
            String codeNorm = normalizeText(wh.getCode());
            if (!codeNorm.isEmpty() && containsToken(normText, codeNorm)) {
                matched.add(wh.getCode());
            }
        }

        // Match exact full warehouse names (EN or FA)
        for (Warehouse wh : warehouses) {
            String nameEn = normalizeText(wh.getNameEn());
            String nameFa = normalizeText(wh.getNameFa());
            if (!nameEn.isEmpty() && containsToken(normText, nameEn)) {
                matched.add(wh.getCode());
            }
            if (!nameFa.isEmpty() && containsToken(normText, nameFa)) {
                matched.add(wh.getCode());
            }
        }

        // Match city names (EN or FA) -> expands to ALL warehouses in that city
        Map<String, List<String>> cityToCodes = new LinkedHashMap<>();
        for (Warehouse wh : warehouses) {
            String cEn = normalizeText(wh.getCityEn());
            String cFa = normalizeText(wh.getCityFa());
            if (!cEn.isEmpty()) {
                cityToCodes.computeIfAbsent(cEn, k -> new ArrayList<>()).add(wh.getCode());
            }
            if (!cFa.isEmpty()) {
                cityToCodes.computeIfAbsent(cFa, k -> new ArrayList<>()).add(wh.getCode());
            }
        }
        for (Map.Entry<String, List<String>> entry : cityToCodes.entrySet()) {
            String city = entry.getKey();
            if (city.length() >= 2 && containsToken(normText, city)) {
                matched.addAll(entry.getValue());
            }
        }

        return new ArrayList<>(matched);
    }

    public List<Warehouse> getAllWarehouses() {
        return warehouseRepository.findAll();
    }

    private boolean containsToken(String paddedNormalizedText, String normalizedToken) {
        String pattern = "(^|[\\s\\-_/])" + Pattern.quote(normalizedToken) + "($|[\\s\\-_/])";
        return Pattern.compile(pattern).matcher(paddedNormalizedText).find();
    }
}
