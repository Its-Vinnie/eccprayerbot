package com.mapharitechnologies.eccprayerbot.util;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class SharedScriptureDetector {
    private static final Set<String> TRANSLATIONS = Set.of(
            "KJV", "NKJV", "NIV", "NIVUK", "NIV11", "NLT", "TPT", "ESV", "AMP", "AMPC", "MSG",
            "ASV", "WEB", "WEBBE", "BBE", "FBV", "RSV", "NRSV", "NRSVUE", "GNT", "DRA", "GNV",
            "TCNT", "RV", "CSB", "HCSB", "NASB", "NASB1995", "NASB2020", "NET", "CEV", "CEB",
            "ERV", "EASY", "NCV", "NIRV", "YLT", "BSB", "LSB", "TLB", "MEV", "JPS", "CJB", "TLV");
    private static final Pattern VERSION = Pattern.compile("^\\s*[\\[(]?([a-zA-Z][a-zA-Z0-9]{1,9})[)\\]]?(?![a-zA-Z0-9])");
    private static final Pattern WORD = Pattern.compile("\\p{L}+(?:['’]\\p{L}+)?");
    private static final Pattern REQUEST = Pattern.compile(
            "(?is)^[\\s\\p{P}\\d]*(?:please\\s+(?:read|fetch|find|explain|compare|share|send)\\b"
                    + "|(?:can|could|would)\\s+(?:you|someone)\\b"
                    + "|(?:read|explain|compare|look up)\\s+(?:this|that|it|the verse|the passage)\\b"
                    + "|thank you\\s*[.!]*\\s*$)");

    private SharedScriptureDetector() {}

    public static String detectTitle(String rawText, BibleReferenceParser parser) {
        if (rawText == null || rawText.isBlank()) return null;
        String text = rawText.replaceAll("\\p{Cf}", "").replace('\u00a0', ' ')
                .replaceAll("https?://\\S+", "").strip();
        if (text.startsWith("/") || text.startsWith("@")) return null;
        List<BibleReferenceParser.TextReference> references = parser.findReferences(text);
        if (references.isEmpty()) return null;

        List<String> titles = new ArrayList<>();
        StringBuilder body = new StringBuilder();
        int previousEnd = 0;
        boolean hasBoundaryReference = false;
        for (BibleReferenceParser.TextReference found : references) {
            String version = null;
            int end = found.end();
            Matcher versionMatcher = VERSION.matcher(text.substring(end));
            if (versionMatcher.find() && TRANSLATIONS.contains(versionMatcher.group(1).toUpperCase(Locale.ROOT))) {
                version = versionMatcher.group(1).toUpperCase(Locale.ROOT);
                end += versionMatcher.end();
            }
            int lineStart = text.lastIndexOf('\n', found.start()) + 1;
            int nextNewline = text.indexOf('\n', end);
            int lineEnd = nextNewline == -1 ? text.length() : nextNewline;
            String beforeOnLine = text.substring(lineStart, found.start());
            String afterOnLine = text.substring(end, lineEnd);
            boolean referenceLine = !hasWords(beforeOnLine) && !hasWords(afterOnLine);
            boolean hasVerse = found.reference().getVerseStart() != null;
            String beforeReference = text.substring(0, found.start()).strip();
            boolean atStart = hasVerse && !hasWords(beforeReference);
            boolean atEnd = hasVerse && !hasWords(text.substring(end))
                    && (beforeReference.matches("(?s)^[\"“‘].*[\"”’]\\s*[-—–(]*\\s*$")
                    || beforeReference.matches("(?s).*[.!?…][\"”’]?\\s*[-—–(]*\\s*$"));
            hasBoundaryReference |= referenceLine || atStart || atEnd;
            body.append(text, previousEnd, found.start()).append(' ');
            previousEnd = end;
            titles.add(found.reference().toDisplayString() + (version == null ? "" : " (" + version + ")"));
        }
        body.append(text.substring(previousEnd));
        long wordCount = WORD.matcher(body).results().count();
        if (!hasBoundaryReference || wordCount < 2 || REQUEST.matcher(body).find()) return null;
        return String.join("; ", titles.stream().distinct().limit(3).toList())
                + (titles.size() > 3 ? "; …" : "") + " — shared";
    }

    public static String manualTitle(String text) {
        String preview = text.replaceAll("\\s+", " ").strip();
        if (preview.length() > 60) preview = preview.substring(0, 57) + "…";
        return "Shared scripture — " + preview;
    }

    private static boolean hasWords(String text) {
        return WORD.matcher(text).find();
    }
}
