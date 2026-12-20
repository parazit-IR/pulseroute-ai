package com.pulseroute.application.service;

import org.springframework.stereotype.Service;

import java.util.*;
import java.util.regex.Pattern;

@Service
public class PolicyExtractionService {

    public record ExtractedPolicyCandidate(
            String originalRule,
            String titleEn,
            String titleFa,
            String policyType,
            List<String> warehouseCodes,
            String action,
            String priority,
            String scope
    ) {}

    private static final Pattern SENTENCE_SPLIT = Pattern.compile("[.\\n؛!؟]+");

    private static final List<Pattern> PERSIAN_DENY_PATTERNS = List.of(
            Pattern.compile("از\\s+انبار(?:های)?\\s+.+?هیچ\\s+کالایی\\s+خارج\\s+نشود"),
            Pattern.compile("خروج\\s+(?:هرگونه\\s+)?کالا\\s+از\\s+انبار(?:های)?\\s+.+?(?:ممنوع|مسدود|متوقف)"),
            Pattern.compile("انبار(?:های)?\\s+.+?(?:مسدود|ممنوع)"),
            Pattern.compile("هیچ\\s+کالایی\\s+از\\s+.+?خارج\\s+نشود"),
            Pattern.compile("ممنوعیت\\s+خروج\\s+(?:کالا\\s+)?از\\s+.+")
    );

    private static final List<Pattern> ENGLISH_DENY_PATTERNS = List.of(
            Pattern.compile("no\\s+goods\\s+(?:may|shall|can)\\s+be\\s+(?:dispatched|transferred|shipped)\\s+(?:or\\s+(?:dispatched|transferred|shipped)\\s+)?out\\s+of\\b"),
            Pattern.compile("block\\s+outbound\\s+(?:transfers?\\s+|goods\\s+|shipments?\\s+)?from\\b"),
            Pattern.compile("prohibit\\s+outbound\\s+(?:transfers?\\s+|goods\\s+|shipments?\\s+)?from\\b"),
            Pattern.compile("outbound\\s+(?:from|embargo\\s+on)\\b"),
            Pattern.compile("do\\s+not\\s+(?:dispatch|transfer|ship)\\s+(?:any\\s+goods\\s+)?from\\b")
    );

    private static final List<Pattern> PERSIAN_ALLOW_PATTERNS = List.of(
            Pattern.compile("اجازه\\s+خروج\\s+(?:کالا\\s+)?از\\s+انبار(?:های)?\\s+"),
            Pattern.compile("خروج\\s+(?:کالا\\s+)?از\\s+انبار(?:های)?\\s+.+?(?:مجاز\\s+است|آزاد\\s+است)")
    );

    private static final List<Pattern> ENGLISH_ALLOW_PATTERNS = List.of(
            Pattern.compile("allow\\s+outbound\\s+(?:transfers?\\s+|goods\\s+|shipments?\\s+)?from\\b"),
            Pattern.compile("permit\\s+outbound\\s+(?:transfers?\\s+|goods\\s+|shipments?\\s+)?from\\b")
    );

    private final WarehouseIdentityResolver warehouseIdentityResolver;

    public PolicyExtractionService(WarehouseIdentityResolver warehouseIdentityResolver) {
        this.warehouseIdentityResolver = warehouseIdentityResolver;
    }

    public List<ExtractedPolicyCandidate> extractCandidates(String rawContent) {
        if (rawContent == null || rawContent.isBlank()) {
            return List.of();
        }
        String[] segments = SENTENCE_SPLIT.split(rawContent);
        List<ExtractedPolicyCandidate> candidates = new ArrayList<>();
        Set<String> seenKeys = new HashSet<>();

        for (String seg : segments) {
            String sentence = seg.trim();
            if (sentence.length() < 8) {
                continue;
            }
            String norm = WarehouseIdentityResolver.normalizeText(sentence);
            String action = detectAction(norm);
            if (action == null) {
                continue;
            }
            List<String> warehouseCodes = warehouseIdentityResolver.extractMentionedWarehouseCodes(sentence);
            if (warehouseCodes.isEmpty()) {
                continue;
            }
            String scope = detectScope(norm);
            String key = action + "|" + scope + "|" + String.join(",", warehouseCodes);
            if (!seenKeys.add(key)) {
                continue;
            }
            String joinedWh = String.join(", ", warehouseCodes);
            String titleEn = ("DENY".equals(action) ? "Mandatory Outbound Block: " : "Outbound Allowance: ") + joinedWh;
            String titleFa = ("DENY".equals(action) ? "ممنوعیت الزامی خروج کالا از انبارهای " : "مجوز خروج کالا از انبارهای ") + joinedWh;

            candidates.add(new ExtractedPolicyCandidate(
                    sentence.endsWith(".") || sentence.endsWith("。") ? sentence : sentence + ".",
                    titleEn,
                    titleFa,
                    "WAREHOUSE_OUTBOUND_BLOCK",
                    warehouseCodes,
                    action,
                    "MANDATORY",
                    scope
            ));
        }

        return candidates;
    }

    private String detectAction(String normalizedSentence) {
        for (Pattern p : PERSIAN_DENY_PATTERNS) {
            if (p.matcher(normalizedSentence).find()) {
                return "DENY";
            }
        }
        for (Pattern p : ENGLISH_DENY_PATTERNS) {
            if (p.matcher(normalizedSentence).find()) {
                return "DENY";
            }
        }
        for (Pattern p : PERSIAN_ALLOW_PATTERNS) {
            if (p.matcher(normalizedSentence).find()) {
                return "ALLOW";
            }
        }
        for (Pattern p : ENGLISH_ALLOW_PATTERNS) {
            if (p.matcher(normalizedSentence).find()) {
                return "ALLOW";
            }
        }
        return null;
    }

    private String detectScope(String normalizedSentence) {
        if (normalizedSentence.contains("inter-warehouse") || normalizedSentence.contains("بین انبار")) {
            return "INTER_WAREHOUSE_TRANSFER";
        }
        if (normalizedSentence.contains("customer order") || normalizedSentence.contains("سفارش مشتری")) {
            return "CUSTOMER_ORDER";
        }
        return "ALL_OUTBOUND_GOODS";
    }
}
