package com.mapharitechnologies.eccprayerbot.service;

import com.mapharitechnologies.eccprayerbot.model.DailyScripture;
import com.mapharitechnologies.eccprayerbot.repository.DailyScriptureStore;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class DailyScriptureServiceTest {
    private final DailyScriptureStore store = mock(DailyScriptureStore.class);
    private final Clock clock = Clock.fixed(Instant.parse("2026-09-14T21:59:00Z"), ZoneId.of("Africa/Johannesburg"));
    private final DailyScriptureService service = new DailyScriptureService(store, clock);

    @Test
    void deduplicatesWithinChatAndDayButSeparatesChatsAndTranslations() {
        List<String> chunks = List.of("<b>John 3:16 (TPT)</b>\n\nSaved sample.", "Second chunk.");
        service.save(-100L, "John 3:16 (TPT)", chunks);
        service.save(-100L, "John 3:16 (TPT)", chunks);
        service.save(-200L, "John 3:16 (TPT)", chunks);
        service.save(123L, "John 3:16 (TPT)", chunks);
        service.save(-100L, "John 3:16 (KJV)", chunks);

        ArgumentCaptor<DailyScripture> entries = ArgumentCaptor.forClass(DailyScripture.class);
        verify(store, times(5)).save(entries.capture());
        List<DailyScripture> saved = entries.getAllValues();
        assertEquals(saved.get(0).id(), saved.get(1).id());
        assertEquals(4, saved.stream().map(DailyScripture::id).distinct().count());
        assertEquals(chunks, saved.get(0).chunks());
        assertEquals(Instant.parse("2026-09-14T22:00:00Z"), saved.get(0).expiresAt());
    }

    @Test
    void midnightExpiresOldListsAndScopesReplayToNewDay() {
        DailyScriptureService nextDay = new DailyScriptureService(store,
                Clock.fixed(Instant.parse("2026-09-14T22:00:00Z"), clock.getZone()));
        assertEquals("2026-09-15", nextDay.today());
        assertFalse(nextDay.isToday(clock.instant()));
        assertTrue(nextDay.list(-100L, "2026-09-14", 0).isEmpty());
        verifyNoInteractions(store);
        nextDay.find(-100L, "old-id");
        verify(store).find(-100L, "2026-09-15", "old-id");
    }

    @Test
    void pagingAndReplayAlwaysUseRequestingChat() {
        service.list(-200L, "2026-09-14", 2);
        verify(store).list(-200L, "2026-09-14", 16, 9);
        service.find(123L, "some-id");
        verify(store).find(123L, "2026-09-14", "some-id");
        assertTrue(service.list(-200L, "2026-09-14", -1).isEmpty());
    }

    @Test
    void sharedCopiesDeduplicateButDifferentWordingDoesNotOverwriteEarlierPassage() {
        service.saveShared(-100L, "John 3:16 — shared", List.of("First shared wording."));
        service.saveShared(-100L, "John 3:16 — shared", List.of("First shared wording."));
        service.saveShared(-100L, "John 3:16 — shared", List.of("Different shared wording."));
        service.saveShared(-200L, "John 3:16 — shared", List.of("First shared wording."));
        ArgumentCaptor<DailyScripture> entries = ArgumentCaptor.forClass(DailyScripture.class);
        verify(store, times(4)).save(entries.capture());
        List<DailyScripture> saved = entries.getAllValues();
        assertEquals(saved.get(0).id(), saved.get(1).id());
        assertEquals(3, saved.stream().map(DailyScripture::id).distinct().count());
    }

    @Test
    void inlineScopeResolutionRejectsMalformedIdsAndOnlyUsesToday() {
        assertTrue(service.findInlineChat("-100").isEmpty());
        verifyNoInteractions(store);
        String id = "5096c840-34f9-49be-9f49-16b82c4cd6d5";
        service.findInlineChat(id);
        verify(store).findChatId(id, "2026-09-14");
    }
}
