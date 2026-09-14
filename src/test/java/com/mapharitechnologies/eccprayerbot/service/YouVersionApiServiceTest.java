package com.mapharitechnologies.eccprayerbot.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.mapharitechnologies.eccprayerbot.model.BibleVerse;
import com.mapharitechnologies.eccprayerbot.util.BibleReferenceParser;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class YouVersionApiServiceTest {

    @ParameterizedTest
    @ValueSource(strings = {"1 cori 13 TPT", "1 cori 13:4-5 TPT"})
    void formatsChapterAndRangeWithNumberedSeparatedVerses(String query) throws Exception {
        String content = "<div class=\"p\"><span class=\"yv-v\" v=\"4\"></span>"
                + "<span class=\"yv-vlbl\">4</span>First sample line"
                + "<br/>continued.</div><div class=\"q1\">"
                + "<span class=\"yv-v\" v=\"5\"></span>"
                + "<span class=\"yv-vlbl\">5</span>Second &amp; final sample.</div>";
        BibleVerse verse = fetch(query, content);

        assertEquals("<b>4</b> First sample line continued. <b>5</b> Second &amp; final sample.", verse.getText());
        assertTrue(verse.formatForTelegram().endsWith(
                "<b>4</b> First sample line continued.\n\n<b>5</b> Second &amp; final sample."));
        assertFalse(verse.formatForTelegram().contains("<span"));
        if (verse.getVerse() == null) {
            assertEquals("4 First sample line continued.", verse.toInlinePreviewText(150));
        }
    }

    @Test
    void preservesSingleVerseNumberAndEscapesText() throws Exception {
        BibleVerse verse = fetch("1 thess 5:16 TPT",
                "<div><span class='yv-v' v='16'></span><span class='yv-vlbl'>16</span>"
                        + "Sample&nbsp;text &lt;example&gt;.</div>");

        assertEquals("<b>16</b> Sample text &lt;example&gt;.", verse.getText());
        assertEquals("1 Thessalonians", verse.getBook());
        assertEquals(16, verse.getVerse());
    }

    @Test
    void preservesCombinedVerseLabels() throws Exception {
        BibleVerse verse = fetch("John 1:1-3 TPT",
                "<div><span class='yv-vlbl'>1–2</span>Combined sample."
                        + "<span class='yv-vlbl'>3</span>Last sample.</div>");

        assertTrue(verse.formatForTelegram().endsWith(
                "<b>1-2</b> Combined sample.\n\n<b>3</b> Last sample."));
    }

    private BibleVerse fetch(String query, String content) throws Exception {
        String body = new ObjectMapper().writeValueAsString(Map.of("content", content));
        YouVersionApiService service = new YouVersionApiService("https://example.test", "test-key", "1849", 2000);
        WebClient client = WebClient.builder().exchangeFunction(request -> {
            String responseBody = "{\"abbreviation\":\"TPT\"}";
            if (request.url().getPath().contains("/passages/")) {
                assertTrue(request.url().getPath().startsWith("/v1/bibles/1849/passages/"));
                assertEquals("format=html&include_headings=false&include_notes=false", request.url().getQuery());
                responseBody = body;
            }
            return Mono.just(ClientResponse.create(HttpStatus.OK)
                    .header("Content-Type", MediaType.APPLICATION_JSON_VALUE)
                    .body(responseBody)
                    .build());
        }).build();
        ReflectionTestUtils.setField(service, "webClient", client);
        return service.fetchVerse(new BibleReferenceParser().parse(query));
    }
}
