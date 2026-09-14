package com.mapharitechnologies.eccprayerbot.handler;

import com.mapharitechnologies.eccprayerbot.analytics.service.AnalyticsTrackingService;
import com.mapharitechnologies.eccprayerbot.model.BibleReference;
import com.mapharitechnologies.eccprayerbot.model.BibleVerse;
import com.mapharitechnologies.eccprayerbot.model.DailyScripture;
import com.mapharitechnologies.eccprayerbot.service.BibleService;
import com.mapharitechnologies.eccprayerbot.service.DailyScriptureService;
import com.mapharitechnologies.eccprayerbot.service.RequestLoggingService;
import com.mapharitechnologies.eccprayerbot.util.BibleReferenceParser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.telegram.telegrambots.meta.api.methods.AnswerCallbackQuery;
import org.telegram.telegrambots.meta.api.methods.send.SendMessage;
import org.telegram.telegrambots.meta.api.objects.*;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.InlineKeyboardMarkup;
import org.telegram.telegrambots.meta.exceptions.TelegramApiException;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class PrayerBotHistoryTest {
    private final BibleService bible = mock(BibleService.class);
    private final DailyScriptureService history = mock(DailyScriptureService.class);
    private PrayerBotHandler bot;

    @BeforeEach
    void setUp() throws Exception {
        bot = spy(new PrayerBotHandler("test-token", "testbot", false, bible,
                new BibleReferenceParser(), mock(RequestLoggingService.class),
                mock(AnalyticsTrackingService.class), history));
        doReturn(new Message()).when(bot).execute(any(SendMessage.class));
        doReturn(true).when(bot).execute(any(AnswerCallbackQuery.class));
        when(history.today()).thenReturn("2026-09-14");
    }

    @Test
    void successfulDeliveryStoresExactSentText() throws Exception {
        BibleVerse verse = BibleVerse.builder().reference("John 3:16").translation("TPT")
                .text("<b>16</b> Sample verse.").build();
        when(bible.getVerse(any(BibleReference.class))).thenReturn(verse);
        bot.onUpdateReceived(update(message(-100L, "/get John 3:16 TPT")));
        ArgumentCaptor<SendMessage> sent = ArgumentCaptor.forClass(SendMessage.class);
        verify(bot).execute(sent.capture());
        verify(history).save(-100L, "John 3:16 (TPT)", List.of(sent.getValue().getText()));
    }

    @Test
    void failedDeliveryDoesNotCreateHistoryEntry() throws Exception {
        when(bible.getVerse(any(BibleReference.class))).thenReturn(BibleVerse.builder()
                .reference("John 3:16").text("Sample.").translation("KJV").build());
        doThrow(new TelegramApiException("Delivery failed")).when(bot).execute(any(SendMessage.class));
        bot.onUpdateReceived(update(message(-100L, "/get John 3:16")));
        verify(history, never()).save(anyLong(), anyString(), anyList());
    }

    @Test
    void replayUsesSavedChunksWithoutFetchingAgain() throws Exception {
        DailyScripture entry = entry("saved-id");
        when(history.find(-100L, "saved-id")).thenReturn(Optional.of(entry));
        bot.onUpdateReceived(callback(-100L, "today|verse|saved-id"));
        ArgumentCaptor<SendMessage> sent = ArgumentCaptor.forClass(SendMessage.class);
        verify(bot, times(2)).execute(sent.capture());
        assertEquals(entry.chunks(), sent.getAllValues().stream().map(SendMessage::getText).toList());
        assertTrue(sent.getAllValues().stream().allMatch(message -> message.getChatId().equals("-100")));
        verifyNoInteractions(bible);
        verify(history, never()).save(anyLong(), anyString(), anyList());
    }

    @Test
    void copiedButtonCannotReplayAnotherChatsScripture() throws Exception {
        when(history.find(-100L, "saved-id")).thenReturn(Optional.of(entry("saved-id")));
        when(history.find(-200L, "saved-id")).thenReturn(Optional.empty());
        bot.onUpdateReceived(callback(-200L, "today|verse|saved-id"));
        verify(history).find(-200L, "saved-id");
        verify(bot, never()).execute(any(SendMessage.class));
        verifyNoInteractions(bible);
    }

    @Test
    void todayShowsPagedButtonsAndAcceptsBotMention() throws Exception {
        when(history.list(-100L, "2026-09-14", 0)).thenReturn(
                IntStream.range(0, 9).mapToObj(index -> entry("id-" + index)).toList());
        bot.onUpdateReceived(update(message(-100L, "/today@testbot scripture")));
        ArgumentCaptor<SendMessage> sent = ArgumentCaptor.forClass(SendMessage.class);
        verify(bot).execute(sent.capture());
        InlineKeyboardMarkup keyboard = (InlineKeyboardMarkup) sent.getValue().getReplyMarkup();
        assertEquals(9, keyboard.getKeyboard().size());
        assertEquals("today|page|2026-09-14|1",
                keyboard.getKeyboard().get(8).get(0).getCallbackData());
        verifyNoInteractions(bible);
    }

    @Test
    void ignoresCommandsAddressedToAnotherBot() {
        bot.onUpdateReceived(update(message(-100L, "/today@anotherbot")));
        verifyNoInteractions(history, bible);
    }

    @Test
    void savesInlineReplyInItsActualChatWithoutFetching() {
        Message original = message(-100L, "John 3:16 (TPT) 📖\n\n16 Sample verse.");
        User viaBot = new User();
        viaBot.setId(987L);
        viaBot.setIsBot(true);
        viaBot.setUserName("testbot");
        original.setViaBot(viaBot);
        Message command = message(-100L, "/save");
        command.setReplyToMessage(original);
        when(history.isToday(any(Instant.class))).thenReturn(true);
        bot.onUpdateReceived(update(command));
        verify(history).saveShared(eq(-100L), eq("John 3:16 (TPT) — shared"), anyList());
        verifyNoInteractions(bible);
    }

    @Test
    void automaticallySavesInlineMessageWithoutACommandOrReply() throws Exception {
        Message shared = message(-100L, "1 Thessalonians 5:16 (TPT) 📖\n\n16 Shared sample.");
        User viaBot = new User();
        viaBot.setId(987L);
        viaBot.setIsBot(true);
        viaBot.setUserName("testbot");
        shared.setViaBot(viaBot);
        when(history.isToday(any(Instant.class))).thenReturn(true);
        bot.onUpdateReceived(update(shared));
        verify(history).saveShared(eq(-100L), eq("1 Thessalonians 5:16 (TPT) — shared"), anyList());
        verify(bot, never()).execute(any(SendMessage.class));
        verifyNoInteractions(bible);
    }

    @Test
    void automaticallySavesPastedScriptureInGroupAndPrivateChatWithoutFetching() throws Exception {
        when(history.isToday(any(Instant.class))).thenReturn(true);
        String passage = "A sample passage pasted from an app.\nJohn 3:16 NIV";
        bot.onUpdateReceived(update(message(-100L, passage)));
        bot.onUpdateReceived(update(message(123L, passage)));
        verify(history).saveShared(-100L, "John 3:16 (NIV) — shared", List.of(passage));
        verify(history).saveShared(123L, "John 3:16 (NIV) — shared", List.of(passage));
        verify(bot, never()).execute(any(SendMessage.class));
        verifyNoInteractions(bible);
    }

    @Test
    void automaticallySavesPassageInCaption() throws Exception {
        Message shared = message(-100L, null);
        shared.setCaption("A sample passage.\nJohn 3:16");
        when(history.isToday(any(Instant.class))).thenReturn(true);
        bot.onUpdateReceived(update(shared));
        verify(history).saveShared(-100L, "John 3:16 — shared", List.of(shared.getCaption()));
        verify(bot, never()).execute(any(SendMessage.class));
        verifyNoInteractions(bible);
    }

    @Test
    void manuallySavesAnUnreferencedPassageFromAHuman() {
        Message command = message(-100L, "/save");
        command.setReplyToMessage(message(-100L, "A shared passage without a reference."));
        when(history.isToday(any(Instant.class))).thenReturn(true);
        bot.onUpdateReceived(update(command));
        verify(history).saveShared(eq(-100L), startsWith("Shared scripture — "),
                eq(List.of("A shared passage without a reference.")));
        verifyNoInteractions(bible);
    }

    @Test
    void doesNotStoreOrdinaryConversationOrReferenceOnlyMessages() throws Exception {
        bot.onUpdateReceived(update(message(-100L, "Amen, thank you everyone")));
        bot.onUpdateReceived(update(message(-100L, "Please read John 3:16")));
        bot.onUpdateReceived(update(message(-100L, "John 3:16 NIV")));
        verifyNoInteractions(history, bible);
        verify(bot, never()).execute(any(SendMessage.class));
    }

    @Test
    void rejectsSavingYesterdayOrAnotherChatsReply() {
        Message command = message(-100L, "/save");
        command.setReplyToMessage(message(-200L, "John 3:16\nA shared passage."));
        bot.onUpdateReceived(update(command));
        verify(history, never()).saveShared(anyLong(), anyString(), anyList());
        command.setReplyToMessage(message(-100L, "John 3:16\nA shared passage."));
        when(history.isToday(any(Instant.class))).thenReturn(false);
        bot.onUpdateReceived(update(command));
        verify(history, never()).saveShared(anyLong(), anyString(), anyList());
    }

    private DailyScripture entry(String id) {
        return new DailyScripture(id, -100L, "2026-09-14", "John 3 (TPT)",
                List.of("<b>1</b> Saved first chunk.", "<b>2</b> Saved second chunk."), Instant.MAX);
    }

    private Message message(Long chatId, String text) {
        Chat chat = new Chat();
        chat.setId(chatId);
        chat.setType(chatId < 0 ? "supergroup" : "private");
        Message message = new Message();
        message.setMessageId(10);
        message.setDate(1789400000);
        message.setChat(chat);
        message.setText(text);
        return message;
    }

    private Update update(Message message) {
        Update update = new Update();
        update.setUpdateId(1);
        update.setMessage(message);
        return update;
    }

    private Update callback(Long chatId, String data) {
        CallbackQuery callback = new CallbackQuery();
        callback.setId("callback-id");
        callback.setData(data);
        callback.setMessage(message(chatId, "Today's scriptures"));
        Update update = new Update();
        update.setUpdateId(2);
        update.setCallbackQuery(callback);
        return update;
    }
}
