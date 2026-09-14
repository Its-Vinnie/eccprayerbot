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
import org.telegram.telegrambots.meta.api.methods.AnswerInlineQuery;
import org.telegram.telegrambots.meta.api.methods.groupadministration.GetChatMember;
import org.telegram.telegrambots.meta.api.methods.updatingmessages.EditMessageText;
import org.telegram.telegrambots.meta.api.objects.chatmember.ChatMemberMember;
import org.telegram.telegrambots.meta.api.objects.chatmember.ChatMemberLeft;
import org.telegram.telegrambots.meta.api.objects.inlinequery.InlineQuery;
import org.telegram.telegrambots.meta.api.objects.inlinequery.result.InlineQueryResultArticle;
import org.telegram.telegrambots.meta.api.objects.inlinequery.inputmessagecontent.InputTextMessageContent;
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
        doReturn(true).when(bot).execute(any(AnswerInlineQuery.class));
        doReturn(true).when(bot).execute(any(EditMessageText.class));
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
        assertEquals(10, keyboard.getKeyboard().size());
        assertEquals("today id-0", keyboard.getKeyboard().get(0).get(0).getSwitchInlineQueryCurrentChat());
        assertEquals("today|page|2026-09-14|1",
                keyboard.getKeyboard().get(9).get(0).getCallbackData());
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

    @Test
    void inlineHistoryShowsLongerPreviewsAndUsesOnlySavedContent() throws Exception {
        String id = "5096c840-34f9-49be-9f49-16b82c4cd6d5";
        DailyScripture saved = new DailyScripture(id, -100L, "2026-09-14", "John 3 (TPT)",
                List.of("<b>1</b> " + "Saved passage &amp; text. ".repeat(35), "<b>2</b> The next saved part."), Instant.MAX);
        when(history.findInlineChat(id)).thenReturn(Optional.of(-100L));
        when(history.list(-100L, "2026-09-14", 0)).thenReturn(List.of(saved));
        doReturn(new ChatMemberMember()).when(bot).execute(any(GetChatMember.class));
        bot.onUpdateReceived(inline("today " + id, "", 123L));

        ArgumentCaptor<AnswerInlineQuery> answers = ArgumentCaptor.forClass(AnswerInlineQuery.class);
        verify(bot).execute(answers.capture());
        AnswerInlineQuery answer = answers.getValue();
        assertEquals(0, answer.getCacheTime());
        assertTrue(answer.getIsPersonal());
        InlineQueryResultArticle article = (InlineQueryResultArticle) answer.getResults().get(0);
        assertEquals(600, article.getDescription().length());
        assertFalse(article.getDescription().contains("&amp;"));
        assertEquals(saved.chunks().get(0), ((InputTextMessageContent) article.getInputMessageContent()).getMessageText());
        assertEquals("today|read|" + id + "|1", article.getReplyMarkup().getKeyboard().get(0).get(1).getCallbackData());
        verifyNoInteractions(bible);
    }

    @Test
    void inlineHistoryChecksMembershipBeforeReadingChatContents() throws Exception {
        when(history.findInlineChat("anchor")).thenReturn(Optional.of(-100L));
        doReturn(new ChatMemberLeft()).when(bot).execute(any(GetChatMember.class));
        bot.onUpdateReceived(inline("today anchor", "", 123L));
        verify(history, never()).list(anyLong(), anyString(), anyInt());
        verifyNoInteractions(bible);
        ArgumentCaptor<AnswerInlineQuery> answers = ArgumentCaptor.forClass(AnswerInlineQuery.class);
        verify(bot).execute(answers.capture());
        assertEquals("today_help", ((InlineQueryResultArticle) answers.getValue().getResults().get(0)).getId());
    }

    @Test
    void privateInlineHistoryBelongsOnlyToThePrivateChatOwner() throws Exception {
        when(history.findInlineChat("anchor")).thenReturn(Optional.of(123L));
        bot.onUpdateReceived(inline("today anchor", "", 999L));
        verify(history, never()).list(anyLong(), anyString(), anyInt());
        when(history.list(123L, "2026-09-14", 0)).thenReturn(List.of(entry("saved")));
        bot.onUpdateReceived(inline("today anchor", "", 123L));
        verify(history).list(123L, "2026-09-14", 0);
        verify(bot, never()).execute(any(GetChatMember.class));
        verifyNoInteractions(bible);
    }

    @Test
    void bareTodayAndExpiredListNeverFallBackToScriptureSearch() throws Exception {
        bot.onUpdateReceived(inline("today", "", 123L));
        when(history.findInlineChat("expired")).thenReturn(Optional.empty());
        bot.onUpdateReceived(inline("today expired", "", 123L));
        verify(history, never()).list(anyLong(), anyString(), anyInt());
        verifyNoInteractions(bible);
        verify(bot, times(2)).execute(any(AnswerInlineQuery.class));
    }

    @Test
    void inlineHistorySupportsScrollingWithoutMixingChats() throws Exception {
        when(history.findInlineChat("anchor")).thenReturn(Optional.of(123L));
        when(history.list(123L, "2026-09-14", 2)).thenReturn(
                IntStream.range(0, 9).mapToObj(index -> entry("id-" + index)).toList());
        bot.onUpdateReceived(inline("today anchor", "2", 123L));
        ArgumentCaptor<AnswerInlineQuery> answers = ArgumentCaptor.forClass(AnswerInlineQuery.class);
        verify(bot).execute(answers.capture());
        assertEquals(8, answers.getValue().getResults().size());
        assertEquals("3", answers.getValue().getNextOffset());
        verify(history).list(123L, "2026-09-14", 2);
    }

    @Test
    void longInlineHistoryPagesReadSavedChunksWithoutRefetching() throws Exception {
        when(history.findInlineChat("saved-id")).thenReturn(Optional.of(123L));
        when(history.find(123L, "saved-id")).thenReturn(Optional.of(entry("saved-id")));
        Update update = callback(-100L, "today|read|saved-id|1");
        update.getCallbackQuery().setMessage(null);
        update.getCallbackQuery().setInlineMessageId("inline-message");
        update.getCallbackQuery().setFrom(user(123L));
        bot.onUpdateReceived(update);
        ArgumentCaptor<EditMessageText> edits = ArgumentCaptor.forClass(EditMessageText.class);
        verify(bot).execute(edits.capture());
        assertEquals("<b>2</b> Saved second chunk.", edits.getValue().getText());
        assertEquals("inline-message", edits.getValue().getInlineMessageId());
        verifyNoInteractions(bible);
    }

    @Test
    void expiredOrUnauthorizedInlinePageCannotReadHistory() throws Exception {
        Update update = callback(-100L, "today|read|saved-id|1");
        update.getCallbackQuery().setMessage(null);
        update.getCallbackQuery().setInlineMessageId("inline-message");
        update.getCallbackQuery().setFrom(user(999L));
        when(history.findInlineChat("saved-id")).thenReturn(Optional.of(123L));
        bot.onUpdateReceived(update);
        when(history.findInlineChat("saved-id")).thenReturn(Optional.empty());
        bot.onUpdateReceived(update);
        verify(history, never()).find(anyLong(), anyString());
        verify(bot, never()).execute(any(EditMessageText.class));
        verifyNoInteractions(bible);
    }

    private Update inline(String text, String offset, Long userId) {
        InlineQuery query = new InlineQuery();
        query.setId("inline-query");
        query.setQuery(text);
        query.setOffset(offset);
        query.setFrom(user(userId));
        Update update = new Update();
        update.setInlineQuery(query);
        return update;
    }

    private User user(Long userId) {
        User user = new User();
        user.setId(userId);
        user.setIsBot(false);
        return user;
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
