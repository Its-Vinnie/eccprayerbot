package com.mapharitechnologies.eccprayerbot.util;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

class SharedScriptureDetectorTest {
    private final BibleReferenceParser parser = new BibleReferenceParser();

    @ParameterizedTest
    @MethodSource("sharedPassages")
    void recognisesSharedPassagesWithoutAssumingAnUnspecifiedTranslation(String text, String expected) {
        assertEquals(expected + " — shared", SharedScriptureDetector.detectTitle(text, parser));
    }

    static Stream<Arguments> sharedPassages() {
        return Stream.of(
                Arguments.of("John 3:16 (TPT) 📖\n\n16 A shared sample passage.", "John 3:16 (TPT)"),
                Arguments.of("A shared sample passage.\nJohn 3:16 NIV\nhttps://bible.com/bible/111/jhn.3.16", "John 3:16 (NIV)"),
                Arguments.of("‭‭JOHN‬ ‭3‬:‭16‬ ‭NIV‬‬\nA shared sample passage.", "John 3:16 (NIV)"),
                Arguments.of("1 Cori. 13:4–7 TPT\n[4] First sample.\n[5] Second sample.", "1 Corinthians 13:4-7 (TPT)"),
                Arguments.of("A shared sample passage.\n1 Thess. 5:16-18 [NKJV]", "1 Thessalonians 5:16-18 (NKJV)"),
                Arguments.of("Psalms 23\n\n1 First sample.\n\n2 Second sample.", "Psalms 23"),
                Arguments.of("“Be joyful.” — 1 Thess 5:16 (NIV)", "1 Thessalonians 5:16 (NIV)"),
                Arguments.of("John 3:16 A shared sample passage.", "John 3:16"),
                Arguments.of("A shared sample passage. John 3:16 NIV", "John 3:16 (NIV)"),
                Arguments.of("John3:16\nA shared sample passage.", "John 3:16"),
                Arguments.of("A shared sample passage.\n— Song of Solomon 2:1", "Song of Solomon 2:1"),
                Arguments.of("John 3 : 16 — 18\nA shared sample passage.", "John 3:16-18"),
                Arguments.of("John 3:16 NIV\nFirst sample.\nRomans 8:1 ESV\nSecond sample.", "John 3:16 (NIV); Romans 8:1 (ESV)"),
                Arguments.of("John 3:16\nNIV\nA shared sample passage.", "John 3:16 (NIV)"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "John 3:16", "John 3:16 NIV", "/get John 3:16 TPT", "@testbot John 3:16",
            "Please read John 3:16", "Please read\nJohn 3:16", "John 3:16\nPlease read this before prayer",
            "John 3:16\nThank you", "John 3:16\nAmen", "We will discuss John 3:16 tonight",
            "Meeting with John at 3:16", "John 3:16\nhttps://bible.com/bible/111/jhn.3.16",
            "https://bible.com/bible/111/jhn.3.16", "Amen, thank you everyone", "John 0:16\nSample passage.",
            "John 3:18-16\nSample passage.", "Job 3 interviews this morning", "John 3 children attend here",
            "John 3:16-4:2\nSample passage."
    })
    void ignoresReferenceOnlyRequestsLinksAndOrdinaryConversation(String text) {
        assertNull(SharedScriptureDetector.detectTitle(text, parser));
    }
}
