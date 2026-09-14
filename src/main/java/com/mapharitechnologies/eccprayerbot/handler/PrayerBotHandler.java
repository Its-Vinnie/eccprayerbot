package com.mapharitechnologies.eccprayerbot.handler;

import com.mapharitechnologies.eccprayerbot.analytics.model.AnalyticsEventType;
import com.mapharitechnologies.eccprayerbot.analytics.service.AnalyticsTrackingService;
import com.mapharitechnologies.eccprayerbot.model.BibleReference;
import com.mapharitechnologies.eccprayerbot.model.BibleVerse;
import com.mapharitechnologies.eccprayerbot.model.BotRequest;
import com.mapharitechnologies.eccprayerbot.model.DailyScripture;
import com.mapharitechnologies.eccprayerbot.service.DailyScriptureService;
import com.mapharitechnologies.eccprayerbot.service.BibleService;
import com.mapharitechnologies.eccprayerbot.service.RequestLoggingService;
import com.mapharitechnologies.eccprayerbot.util.BibleReferenceParser;
import com.mapharitechnologies.eccprayerbot.util.MessageSplitter;
import com.mapharitechnologies.eccprayerbot.util.TelegramTextSnapshot;
import com.mapharitechnologies.eccprayerbot.util.SharedScriptureDetector;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.telegram.telegrambots.bots.TelegramLongPollingBot;
import org.telegram.telegrambots.meta.api.methods.AnswerInlineQuery;
import org.telegram.telegrambots.meta.api.methods.AnswerCallbackQuery;
import org.telegram.telegrambots.meta.api.methods.groupadministration.GetChatMember;
import org.telegram.telegrambots.meta.api.objects.chatmember.ChatMember;
import org.telegram.telegrambots.meta.api.objects.chatmember.ChatMemberRestricted;
import org.springframework.web.util.HtmlUtils;
import org.telegram.telegrambots.meta.api.methods.updatingmessages.EditMessageText;
import org.telegram.telegrambots.meta.api.methods.send.SendMessage;
import org.telegram.telegrambots.meta.api.objects.Chat;
import org.telegram.telegrambots.meta.api.objects.ChatMemberUpdated;
import org.telegram.telegrambots.meta.api.objects.Message;
import org.telegram.telegrambots.meta.api.methods.updates.DeleteWebhook;
import org.telegram.telegrambots.meta.api.objects.Update;
import org.telegram.telegrambots.meta.api.objects.User;
import org.telegram.telegrambots.meta.api.objects.CallbackQuery;
import org.telegram.telegrambots.meta.api.objects.inlinequery.InlineQuery;
import org.telegram.telegrambots.meta.api.objects.inlinequery.inputmessagecontent.InputTextMessageContent;
import org.telegram.telegrambots.meta.api.objects.inlinequery.result.InlineQueryResult;
import org.telegram.telegrambots.meta.api.objects.inlinequery.result.InlineQueryResultArticle;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.InlineKeyboardMarkup;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.buttons.InlineKeyboardButton;
import org.telegram.telegrambots.meta.exceptions.TelegramApiException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * Main Telegram Bot Handler
 *
 * Product Principle: ECCPrayerBot must always serve the sermon and never interrupt it.
 *
 * Behavior:
 * - Only responds when mentioned (@botusername)
 * - Fetches Bible verses instantly (target < 2 seconds)
 * - Provides clean, readable formatting
 * - Gives polite, minimal error messages
 * - Never sends unsolicited messages
 */
@Component
public class PrayerBotHandler extends TelegramLongPollingBot {

    private static final Logger logger = LoggerFactory.getLogger(PrayerBotHandler.class);
    private static final String INLINE_TRUNCATION_NOTE =
            "\n\n<i>Chapter truncated in inline mode. Use /get with this reference to read the full chapter.</i>";
    private static final String INLINE_CHAPTER_CALLBACK_PREFIX = "chapter";

    private final String botUsername;
    private final BibleService bibleService;
    private final BibleReferenceParser referenceParser;
    private final RequestLoggingService loggingService;
    private final AnalyticsTrackingService analyticsTrackingService;
    private final DailyScriptureService dailyScriptureService;

    public PrayerBotHandler(
            @Value("${telegram.bot.token}") String botToken,
            @Value("${telegram.bot.username}") String botUsername,
            @Value("${telegram.bot.clear-webhook-on-startup:true}") boolean clearWebhookOnStartup,
            BibleService bibleService,
            BibleReferenceParser referenceParser,
            RequestLoggingService loggingService,
            AnalyticsTrackingService analyticsTrackingService,
            DailyScriptureService dailyScriptureService) {

        super(botToken);
        this.botUsername = botUsername;
        this.bibleService = bibleService;
        this.referenceParser = referenceParser;
        this.loggingService = loggingService;
        this.analyticsTrackingService = analyticsTrackingService;
        this.dailyScriptureService = dailyScriptureService;

        if (clearWebhookOnStartup) {
            clearWebhooks(botToken);
        }
        logger.info("ECCPrayerBot initialized as @{}", botUsername);
    }

    private void clearWebhooks(String botToken) {
        try {
            logger.info("Clearing any existing webhooks before starting long polling...");
            execute(new DeleteWebhook());
        } catch (TelegramApiException e) {
            logger.warn("Failed to clear webhooks: {}", e.getMessage());
        }
    }

    @Override
    public String getBotUsername() {
        return botUsername;
    }

    @Override
    public void onUpdateReceived(Update update) {
        if (update.hasMyChatMember()) {
            handleMyChatMemberUpdate(update.getUpdateId(), update.getMyChatMember());
            return;
        }

        if (update.hasCallbackQuery()) {
            handleCallbackQuery(update.getUpdateId(), update.getCallbackQuery());
            return;
        }

        // Handle inline queries
        if (update.hasInlineQuery()) {
            handleInlineQuery(update.getUpdateId(), update.getInlineQuery());
            return;
        }

        Message message = null;
        if (update.hasMessage()) {
            message = update.getMessage();
        } else if (update.hasChannelPost()) {
            message = update.getChannelPost();
        }

        if (message == null) {
            return;
        }

        if (rememberSharedScripture(message) || !message.hasText() || message.getViaBot() != null) return;

        String messageText = message.getText();
        Long chatId = message.getChatId();
        Chat chat = message.getChat();
        User user = message.getFrom();
        Instant occurredAt = toInstant(message.getDate());

        if (isHistoryCommand(messageText, "today")) {
            showToday(chat, dailyScriptureService.today(), 0);
            return;
        }
        if (isHistoryCommand(messageText, "save")) {
            try {
                Message original = message.getReplyToMessage();
                boolean saved = original != null && chatId.equals(original.getChatId()) && saveScriptureMessage(original, true);
                sendMessage(chatId, saved ? "Saved for this chat. Use /today to bring it back."
                        : "Reply with /save to a scripture message shared in this chat today. Include the verse as text or a caption.");
            } catch (RuntimeException exception) {
                logger.warn("Unable to save scripture in chat {}", chatId, exception);
                sendMessage(chatId, "Scripture history is unavailable right now. Please try again shortly.");
            }
            return;
        }

        if (isStartCommand(messageText)) {
            analyticsTrackingService.trackMessageInteraction(
                    update.getUpdateId(),
                    chat,
                    user,
                    messageText,
                    AnalyticsEventType.START_COMMAND,
                    true,
                    0L,
                    null,
                    occurredAt
            );
            return;
        }

        // Handle /search command
        if (isSearchCommand(messageText)) {
            handleSearchCommand(update.getUpdateId(), chat, chatId, messageText, user, occurredAt);
            return;
        }

        // Only respond to direct triggers (@mention, /get, /find, get, find)
        if (!isDirectTrigger(messageText)) {
            if (isPrivateChat(chat)) {
                analyticsTrackingService.trackMessageInteraction(
                        update.getUpdateId(),
                        chat,
                        user,
                        messageText,
                        AnalyticsEventType.PRIVATE_MESSAGE,
                        true,
                        0L,
                        null,
                        occurredAt
                );
            } else if (isGroupChat(chat)) {
                analyticsTrackingService.trackMessageInteraction(
                        update.getUpdateId(),
                        chat,
                        user,
                        null,
                        AnalyticsEventType.GROUP_MESSAGE,
                        null,
                        0L,
                        null,
                        occurredAt
                );
            }
            return;
        }

        logger.info("Verse request in chat {}: {}", chatId, messageText);

        // Start timing
        long startTime = System.currentTimeMillis();

        // Create request log
        // Note: For channel posts, message.getFrom() might be null or a "Channel" user
        BotRequest request = BotRequest.createFromMessage(
                chatId,
                user != null ? user.getId() : 0L,
                user != null ? user.getUserName() : "Channel",
                user != null ? user.getFirstName() : "Channel",
                messageText
        );

        try {
            // Parse Bible reference
            BibleReference reference = referenceParser.parse(messageText);

            if (reference == null) {
                handleInvalidReference(update.getUpdateId(), chat, user, chatId, startTime, request, messageText, occurredAt);
                return;
            }

            // Fetch verse(s)
            BibleVerse verse;
            if (reference.hasSpecificVerses()) {
                verse = bibleService.getSpecificVerses(reference);
            } else {
                verse = bibleService.getVerse(reference);
            }

            if (verse == null || verse.getText() == null) {
                handleFetchFailure(update.getUpdateId(), chat, user, chatId, reference, startTime, request, messageText, occurredAt);
                return;
            }

            // Send verse
            sendVerse(chatId, verse);

            // Log success
            long responseTime = System.currentTimeMillis() - startTime;
            loggingService.logSuccess(request, reference.toDisplayString(), responseTime);
            analyticsTrackingService.trackMessageInteraction(
                    update.getUpdateId(),
                    chat,
                    user,
                    messageText,
                    AnalyticsEventType.VERSE_REQUEST,
                    true,
                    responseTime,
                    reference.toDisplayString(),
                    occurredAt
            );

            logger.info("Successfully sent verse {} to chat {} in {}ms",
                    reference.toDisplayString(), chatId, responseTime);

        } catch (Exception e) {
            handleGeneralError(update.getUpdateId(), chat, user, chatId, startTime, request, e, messageText, occurredAt);
        }
    }

    /**
     * Handle inline queries - users type @botusername followed by a Bible reference
     */
    private void handleInlineQuery(Integer updateId, InlineQuery inlineQuery) {
        String queryText = inlineQuery.getQuery().trim();
        Instant occurredAt = Instant.now();

        if (queryText.equalsIgnoreCase("today") || queryText.toLowerCase(java.util.Locale.ROOT).startsWith("today ")) {
            handleTodayInlineQuery(inlineQuery);
            return;
        }

        if (queryText.isEmpty()) {
            answerInlineWithHint(inlineQuery.getId());
            return;
        }

        logger.info("Inline query from user {}: {}", inlineQuery.getFrom().getId(), queryText);

        long startTime = System.currentTimeMillis();

        try {
            // First try parsing as a Bible reference (e.g. "John 3:16")
            BibleReference reference = referenceParser.parse(queryText);

            if (reference != null) {
                BibleVerse verse;
                if (reference.hasSpecificVerses()) {
                    verse = bibleService.getSpecificVerses(reference);
                } else {
                    verse = bibleService.getVerse(reference);
                }

                if (verse != null && verse.getText() != null) {
                    List<InlineQueryResult> results = new ArrayList<>();
                    results.add(buildInlineArticle(verse, "ref_" + reference.toDisplayString().hashCode()));

                    AnswerInlineQuery answer = AnswerInlineQuery.builder()
                            .inlineQueryId(inlineQuery.getId())
                            .results(results)
                            .cacheTime(300)
                            .isPersonal(false)
                            .build();
                    execute(answer);

                    long responseTime = System.currentTimeMillis() - startTime;
                    analyticsTrackingService.trackInlineInteraction(
                            updateId,
                            inlineQuery.getFrom(),
                            queryText,
                            true,
                            responseTime,
                            reference.toDisplayString(),
                            occurredAt
                    );
                    logger.info("Inline query answered for {} in {}ms", reference.toDisplayString(), responseTime);
                    return;
                }
            }

            // Not a reference or verse not found — try text search
            if (queryText.length() >= 3) {
                handleInlineSearch(updateId, inlineQuery.getFrom(), inlineQuery.getId(), queryText, startTime, occurredAt);
            } else {
                answerInlineWithHint(inlineQuery.getId());
            }

        } catch (Exception e) {
            logger.error("Error handling inline query: {}", queryText, e);
            analyticsTrackingService.trackInlineInteraction(
                    updateId,
                    inlineQuery.getFrom(),
                    queryText,
                    false,
                    System.currentTimeMillis() - startTime,
                    null,
                    occurredAt
            );
            try {
                AnswerInlineQuery answer = AnswerInlineQuery.builder()
                        .inlineQueryId(inlineQuery.getId())
                        .results(new ArrayList<>())
                        .cacheTime(5)
                        .build();
                execute(answer);
            } catch (TelegramApiException ex) {
                logger.error("Failed to send empty inline answer", ex);
            }
        }
    }

    /**
     * Handle inline text search — find verses matching a quote or paraphrase
     */
    private void handleInlineSearch(Integer updateId, User user, String inlineQueryId, String query,
                                    long startTime, Instant occurredAt) {
        try {
            List<BibleVerse> searchResults = bibleService.searchVerses(query);

            if (searchResults.isEmpty()) {
                AnswerInlineQuery answer = AnswerInlineQuery.builder()
                        .inlineQueryId(inlineQueryId)
                        .results(new ArrayList<>())
                        .switchPmText("No verses found for: " + truncate(query, 40))
                        .switchPmParameter("search")
                        .cacheTime(60)
                        .isPersonal(false)
                        .build();
                execute(answer);
                analyticsTrackingService.trackInlineInteraction(
                        updateId,
                        user,
                        query,
                        true,
                        System.currentTimeMillis() - startTime,
                        null,
                        occurredAt
                );
                return;
            }

            List<InlineQueryResult> results = new ArrayList<>();
            for (int i = 0; i < searchResults.size(); i++) {
                BibleVerse verse = searchResults.get(i);
                results.add(buildInlineArticle(verse, "search_" + i + "_" + query.hashCode()));
            }

            AnswerInlineQuery answer = AnswerInlineQuery.builder()
                    .inlineQueryId(inlineQueryId)
                    .results(results)
                    .cacheTime(300)
                    .isPersonal(false)
                    .build();
            execute(answer);

            long responseTime = System.currentTimeMillis() - startTime;
            analyticsTrackingService.trackInlineInteraction(
                    updateId,
                    user,
                    query,
                    true,
                    responseTime,
                    searchResults.get(0).getReference(),
                    occurredAt
            );
            logger.info("Inline search returned {} results for '{}' in {}ms",
                    results.size(), query, responseTime);

        } catch (Exception e) {
            logger.error("Error in inline search for: {}", query, e);
            analyticsTrackingService.trackInlineInteraction(
                    updateId,
                    user,
                    query,
                    false,
                    System.currentTimeMillis() - startTime,
                    null,
                    occurredAt
            );
            try {
                AnswerInlineQuery answer = AnswerInlineQuery.builder()
                        .inlineQueryId(inlineQueryId)
                        .results(new ArrayList<>())
                        .cacheTime(5)
                        .build();
                execute(answer);
            } catch (TelegramApiException ex) {
                logger.error("Failed to send empty inline answer", ex);
            }
        }
    }

    /**
     * Build an InlineQueryResultArticle from a BibleVerse
     */
    private InlineQueryResultArticle buildInlineArticle(BibleVerse verse, String id) {
        InputTextMessageContent messageContent = new InputTextMessageContent();
        messageContent.setMessageText(buildInlineMessageText(verse));
        messageContent.setParseMode("HTML");
        messageContent.setDisableWebPagePreview(true);

        InlineQueryResultArticle article = new InlineQueryResultArticle();
        article.setId(id);
        article.setTitle(verse.getReference());
        article.setDescription(verse.toInlinePreviewText(150));
        article.setReplyMarkup(buildInlineReplyMarkup(verse, 0));
        article.setInputMessageContent(messageContent);
        return article;
    }

    /**
     * Telegram inline results cannot exceed a single message payload.
     * For long chapter requests, return the first safe chunk with a continuation note.
     */
    private String buildInlineMessageText(BibleVerse verse) {
        String fullText = verse.formatForTelegram();
        List<String> chunks = MessageSplitter.split(fullText);

        if (chunks.isEmpty()) {
            return fullText;
        }

        if (chunks.size() == 1) {
            return chunks.get(0);
        }

        if (isChapterResult(verse)) {
            return chunks.get(0);
        }

        return MessageSplitter.toInlineMessage(fullText, INLINE_TRUNCATION_NOTE);
    }

    /**
     * Telegram inline mode can't send multiple messages to the target chat on one tap,
     * but it can edit the inserted inline message. For long chapter results, page through chunks.
     */
    private void handleCallbackQuery(Integer updateId, CallbackQuery callbackQuery) {
        if (callbackQuery.getData() != null && callbackQuery.getData().startsWith("today|")) {
            handleTodayCallback(callbackQuery);
            return;
        }
        Chat chat = null;
        Instant occurredAt = Instant.now();
        try {
            String data = callbackQuery.getData();
            if ("noop".equals(data)) {
                acknowledgeCallback(callbackQuery, null);
                return;
            }
            if (data == null || !data.startsWith(INLINE_CHAPTER_CALLBACK_PREFIX + "|")) {
                analyticsTrackingService.trackCallbackInteraction(updateId, chat, callbackQuery.getFrom(), data, false, occurredAt);
                return;
            }

            ChapterPage chapterPage = parseChapterPage(data);
            if (chapterPage == null) {
                acknowledgeCallback(callbackQuery, "Unable to open chapter page.");
                analyticsTrackingService.trackCallbackInteraction(updateId, chat, callbackQuery.getFrom(), data, false, occurredAt);
                return;
            }

            BibleReference reference = chapterPage.reference();
            BibleVerse verse = bibleService.getVerse(reference);
            if (verse == null || verse.getText() == null || verse.getText().isBlank()) {
                acknowledgeCallback(callbackQuery, "Unable to load that chapter.");
                analyticsTrackingService.trackCallbackInteraction(updateId, chat, callbackQuery.getFrom(), data, false, occurredAt);
                return;
            }

            List<String> chunks = MessageSplitter.split(verse.formatForTelegram());
            if (chunks.isEmpty()) {
                acknowledgeCallback(callbackQuery, null);
                analyticsTrackingService.trackCallbackInteraction(updateId, chat, callbackQuery.getFrom(), data, false, occurredAt);
                return;
            }

            int page = Math.max(0, Math.min(chapterPage.page(), chunks.size() - 1));
            EditMessageText editMessage = EditMessageText.builder()
                    .inlineMessageId(callbackQuery.getInlineMessageId())
                    .text(chunks.get(page))
                    .parseMode("HTML")
                    .disableWebPagePreview(true)
                    .replyMarkup(buildInlineReplyMarkup(verse, page))
                    .build();

            execute(editMessage);
            acknowledgeCallback(callbackQuery, "Page " + (page + 1) + " of " + chunks.size());
            analyticsTrackingService.trackCallbackInteraction(updateId, chat, callbackQuery.getFrom(), data, true, occurredAt);
            logger.info("Edited inline chapter {} to page {}", reference.toDisplayString(), page + 1);
        } catch (Exception e) {
            logger.warn("Failed to handle inline chapter pagination", e);
            acknowledgeCallback(callbackQuery, "Unable to open chapter page.");
            analyticsTrackingService.trackCallbackInteraction(updateId, chat, callbackQuery.getFrom(),
                    callbackQuery.getData(), false, occurredAt);
        }
    }

    private void acknowledgeCallback(CallbackQuery callbackQuery, String text) {
        try {
            AnswerCallbackQuery answer = AnswerCallbackQuery.builder()
                    .callbackQueryId(callbackQuery.getId())
                    .text(text)
                    .build();
            execute(answer);
        } catch (TelegramApiException e) {
            logger.debug("Failed to answer callback query {}", callbackQuery.getId(), e);
        }
    }

    private InlineKeyboardMarkup buildInlineReplyMarkup(BibleVerse verse, int page) {
        if (!isChapterResult(verse)) {
            return null;
        }

        List<String> chunks = MessageSplitter.split(verse.formatForTelegram());
        if (chunks.size() <= 1) {
            return null;
        }

        int safePage = Math.max(0, Math.min(page, chunks.size() - 1));
        List<InlineKeyboardButton> row = new ArrayList<>();

        if (safePage > 0) {
            row.add(InlineKeyboardButton.builder()
                    .text("Prev")
                    .callbackData(buildChapterCallbackData(verse, safePage - 1))
                    .build());
        }

        row.add(InlineKeyboardButton.builder()
                .text((safePage + 1) + "/" + chunks.size())
                .callbackData("noop")
                .build());

        if (safePage < chunks.size() - 1) {
            row.add(InlineKeyboardButton.builder()
                    .text("Next")
                    .callbackData(buildChapterCallbackData(verse, safePage + 1))
                    .build());
        }

        return InlineKeyboardMarkup.builder()
                .keyboardRow(row)
                .build();
    }

    private boolean isChapterResult(BibleVerse verse) {
        return verse != null
                && verse.getBook() != null
                && verse.getChapter() != null
                && verse.getVerse() == null;
    }

    private String buildChapterCallbackData(BibleVerse verse, int page) {
        String translation = verse.getTranslation() == null || verse.getTranslation().isBlank()
                ? "KJV"
                : verse.getTranslation().trim().toUpperCase();
        return INLINE_CHAPTER_CALLBACK_PREFIX + "|"
                + verse.getBook() + "|"
                + verse.getChapter() + "|"
                + translation + "|"
                + page;
    }

    private ChapterPage parseChapterPage(String data) {
        String[] parts = data.split("\\|", 5);
        if (parts.length != 5 || !INLINE_CHAPTER_CALLBACK_PREFIX.equals(parts[0])) {
            return null;
        }

        try {
            BibleReference reference = BibleReference.builder()
                    .book(parts[1])
                    .chapter(Integer.parseInt(parts[2]))
                    .translation(parts[3])
                    .build();
            return new ChapterPage(reference, Integer.parseInt(parts[4]));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /**
     * Answer inline query with a usage hint when no valid reference is detected
     */
    private void answerInlineWithHint(String inlineQueryId) {
        try {
            AnswerInlineQuery answer = AnswerInlineQuery.builder()
                    .inlineQueryId(inlineQueryId)
                    .results(new ArrayList<>())
                    .switchPmText("Type a reference e.g. John 3:16")
                    .switchPmParameter("help")
                    .cacheTime(300)
                    .isPersonal(false)
                    .build();

            execute(answer);
        } catch (TelegramApiException e) {
            logger.error("Failed to send inline hint", e);
        }
    }

    /**
     * Answer inline query when a verse couldn't be found
     */
    private void answerInlineEmpty(String inlineQueryId, String reference) {
        try {
            AnswerInlineQuery answer = AnswerInlineQuery.builder()
                    .inlineQueryId(inlineQueryId)
                    .results(new ArrayList<>())
                    .switchPmText("Verse not found: " + reference)
                    .switchPmParameter("not_found")
                    .cacheTime(30)
                    .isPersonal(false)
                    .build();

            execute(answer);
        } catch (TelegramApiException e) {
            logger.error("Failed to send empty inline answer for {}", reference, e);
        }
    }

    /**
     * Truncate text to a max length for inline result descriptions
     */
    private String truncate(String text, int maxLength) {
        if (text == null) return "";
        // Strip any HTML tags for the description
        String plain = text.replaceAll("<[^>]+>", "").replaceAll("\\s+", " ").trim();
        if (plain.length() <= maxLength) return plain;
        return plain.substring(0, maxLength - 3) + "...";
    }

    /**
     * Check if the message is a /search command
     */
    private boolean isSearchCommand(String messageText) {
        if (messageText == null) return false;
        String lower = messageText.toLowerCase().trim();
        return lower.startsWith("/search") || lower.startsWith("search ");
    }

    private boolean isStartCommand(String messageText) {
        if (messageText == null) return false;
        String lower = messageText.toLowerCase().trim();
        return lower.startsWith("/start");
    }

    /**
     * Handle /search command — find verses matching a quote or phrase
     */
    private void handleSearchCommand(Integer updateId, Chat chat, Long chatId, String messageText,
                                     User user, Instant occurredAt) {
        // Extract the search query
        String query = messageText.replaceAll("(?i)^/?search(@\\w+)?\\s*", "").trim();

        if (query.isEmpty()) {
            sendMessage(chatId, "Please provide a phrase to search for.\n\nExample: <code>/search For God so loved the world</code>");
            analyticsTrackingService.trackMessageInteraction(
                    updateId, chat, user, messageText, AnalyticsEventType.SEARCH_REQUEST,
                    false, 0L, null, occurredAt
            );
            return;
        }

        logger.info("Search request in chat {}: {}", chatId, query);
        long startTime = System.currentTimeMillis();

        try {
            List<BibleVerse> results = bibleService.searchVerses(query);

            if (results.isEmpty()) {
                sendMessage(chatId, "No verses found matching: <i>" + escapeHtml(query) + "</i>");
                analyticsTrackingService.trackMessageInteraction(
                        updateId, chat, user, messageText, AnalyticsEventType.SEARCH_REQUEST,
                        true, System.currentTimeMillis() - startTime, null, occurredAt
                );
                return;
            }

            // Send the top result as a full verse
            BibleVerse topResult = results.get(0);
            sendVerse(chatId, topResult);

            // If there are more results, show them as a list
            if (results.size() > 1) {
                StringBuilder moreResults = new StringBuilder();
                moreResults.append("<b>Other matches:</b>\n");
                for (int i = 1; i < results.size(); i++) {
                    BibleVerse v = results.get(i);
                    moreResults.append("• <b>").append(v.getReference()).append("</b> — ")
                            .append(truncate(v.getText(), 80)).append("\n");
                }
                moreResults.append("\n<i>Use /get followed by a reference to read any of these.</i>");
                sendMessage(chatId, moreResults.toString());
            }

            long responseTime = System.currentTimeMillis() - startTime;
            analyticsTrackingService.trackMessageInteraction(
                    updateId, chat, user, messageText, AnalyticsEventType.SEARCH_REQUEST,
                    true, responseTime, topResult.getReference(), occurredAt
            );
            logger.info("Search completed for '{}' in chat {} in {}ms ({} results)",
                    query, chatId, responseTime, results.size());

        } catch (Exception e) {
            sendMessage(chatId, "Sorry, I encountered an issue searching. Please try again.");
            analyticsTrackingService.trackMessageInteraction(
                    updateId, chat, user, messageText, AnalyticsEventType.SEARCH_REQUEST,
                    false, System.currentTimeMillis() - startTime, null, occurredAt
            );
            logger.error("Error in search for '{}' in chat {}", query, chatId, e);
        }
    }

    /**
     * Escape HTML special characters for Telegram messages
     */
    private String escapeHtml(String text) {
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    /**
     * Check if the message is a direct trigger (@mention, /command, or plain get/find)
     */
    private boolean isDirectTrigger(String messageText) {
        if (messageText == null) return false;

        String lower = messageText.toLowerCase().trim();

        // @eccprayerbot mention
        String mention = "@" + botUsername.toLowerCase();
        if (lower.contains(mention)) return true;

        // Slash commands: /get, /find (handles /get@eccprayerbot in groups)
        if (lower.startsWith("/get") || lower.startsWith("/find")) return true;

        // Plain text: "get/Get/GET John 3:16" or "find/Find/FIND Romans 8:28"
        if (lower.startsWith("get ") || lower.startsWith("get\n")
                || lower.startsWith("find ") || lower.startsWith("find\n")) return true;

        return false;
    }

    /**
     * Send a Bible verse to the chat
     */
    private void sendVerse(Long chatId, BibleVerse verse) {
        try {
            String fullText = verse.formatForTelegram();
            List<String> chunks = MessageSplitter.split(fullText);
            sendAdditionalChunks(chatId, chunks, 0);
            try {
                String version = verse.getVersionName() == null ? verse.getTranslation() : verse.getVersionName();
                dailyScriptureService.save(chatId, verse.getReference() + " (" + version + ")", chunks);
            } catch (RuntimeException exception) {
                logger.warn("Verse delivered but daily history could not be saved in chat {}", chatId, exception);
                sendMessage(chatId, "Scripture sent, but it could not be added to /today right now.");
            }

        } catch (TelegramApiException e) {
            logger.error("Failed to send verse to chat {}", chatId, e);
            throw new RuntimeException("Failed to send message", e);
        }
    }

    /**
     * Send a simple text message
     */
    private void sendMessage(Long chatId, String text) {
        try {
            SendMessage message = SendMessage.builder()
                    .chatId(chatId.toString())
                    .text(text)
                    .parseMode("HTML")
                    .disableWebPagePreview(true)
                    .build();

            execute(message);

        } catch (TelegramApiException e) {
            logger.error("Failed to send message to chat {}", chatId, e);
        }
    }

    private void sendAdditionalChunks(Long chatId, List<String> chunks, int startIndex) throws TelegramApiException {
        for (int i = startIndex; i < chunks.size(); i++) {
            SendMessage message = SendMessage.builder()
                    .chatId(chatId.toString())
                    .text(chunks.get(i))
                    .parseMode("HTML")
                    .disableWebPagePreview(true)
                    .build();

            execute(message);
        }
    }

    private record ChapterPage(BibleReference reference, int page) {
    }

    private boolean isHistoryCommand(String text, String command) {
        String first = text.trim().split("\\s+", 2)[0];
        return first.equalsIgnoreCase("/" + command)
                || first.equalsIgnoreCase("/" + command + "@" + botUsername);
    }

    private boolean rememberSharedScripture(Message message) {
        try {
            return saveScriptureMessage(message, false);
        } catch (RuntimeException exception) {
            logger.warn("Unable to save shared scripture in chat {}", message.getChatId(), exception);
            return false;
        }
    }

    private boolean saveScriptureMessage(Message original, boolean manuallySelected) {
        String text = original.hasText() ? original.getText() : original.getCaption();
        if (text == null || text.isBlank() || original.getDate() == null) {
            return false;
        }
        String title = SharedScriptureDetector.detectTitle(text, referenceParser);
        if (title == null && manuallySelected) title = SharedScriptureDetector.manualTitle(text);
        if (title == null || !dailyScriptureService.isToday(toInstant(original.getDate()))) return false;
        dailyScriptureService.saveShared(original.getChatId(), title,
                MessageSplitter.split(TelegramTextSnapshot.toHtml(original)));
        return true;
    }

    private void showToday(Chat chat, String day, int page) {
        Long chatId = chat.getId();
        try {
            if (!dailyScriptureService.today().equals(day)) {
                sendMessage(chatId, "That list is from a previous day. Use /today for today's scriptures.");
                return;
            }
            List<DailyScripture> entries = dailyScriptureService.list(chatId, day, page);
            if (entries.isEmpty()) {
                sendMessage(chatId, page == 0
                        ? "No scriptures saved in this chat today. Share a passage with its reference, use /get, or reply /save to a scripture."
                        : "No more scriptures on this page. Use /today to return to the first page.");
                return;
            }
            List<List<InlineKeyboardButton>> rows = new ArrayList<>();
            if (isPrivateChat(chat) || isGroupChat(chat)) {
                rows.add(List.of(InlineKeyboardButton.builder().text("Browse inline · larger previews")
                        .switchInlineQueryCurrentChat("today " + entries.get(0).id()).build()));
            }
            for (DailyScripture entry : entries.subList(0, Math.min(entries.size(), DailyScriptureService.PAGE_SIZE))) {
                rows.add(List.of(InlineKeyboardButton.builder().text(entry.title())
                        .callbackData("today|verse|" + entry.id()).build()));
            }
            List<InlineKeyboardButton> navigation = new ArrayList<>();
            if (page > 0) navigation.add(InlineKeyboardButton.builder().text("‹ Previous")
                    .callbackData("today|page|" + day + "|" + (page - 1)).build());
            if (entries.size() > DailyScriptureService.PAGE_SIZE) navigation.add(InlineKeyboardButton.builder().text("Next ›")
                    .callbackData("today|page|" + day + "|" + (page + 1)).build());
            if (!navigation.isEmpty()) rows.add(navigation);
            execute(SendMessage.builder().chatId(chatId.toString())
                    .text("Today's scriptures — " + day + " (page " + (page + 1) + ")\nTap Browse inline to preview passages, or tap a reference to share it immediately.")
                    .replyMarkup(InlineKeyboardMarkup.builder().keyboard(rows).build()).build());
        } catch (Exception exception) {
            logger.warn("Unable to list daily scriptures in chat {}", chatId, exception);
            sendMessage(chatId, "Scripture history is unavailable right now. Please try again shortly.");
        }
    }

    private void handleTodayCallback(CallbackQuery callback) {
        if (callback.getData().startsWith("today|read|")) {
            handleSavedInlinePage(callback);
            return;
        }
        if (!(callback.getMessage() instanceof Message sourceMessage)) {
            acknowledgeCallback(callback, "Use /today inside the chat where the scripture was shared.");
            return;
        }
        Long chatId = callback.getMessage().getChatId();
        try {
            String[] parts = callback.getData().split("\\|", -1);
            if (parts.length == 3 && "verse".equals(parts[1])) {
                DailyScripture entry = dailyScriptureService.find(chatId, parts[2]).orElse(null);
                if (entry == null) {
                    acknowledgeCallback(callback, "This scripture is no longer in today's list for this chat.");
                    return;
                }
                acknowledgeCallback(callback, null);
                sendAdditionalChunks(chatId, entry.chunks(), 0);
            } else if (parts.length == 4 && "page".equals(parts[1])) {
                int page = Integer.parseInt(parts[3]);
                if (page < 0 || page > 10000) throw new IllegalArgumentException("Invalid page");
                acknowledgeCallback(callback, null);
                showToday(sourceMessage.getChat(), parts[2], page);
            } else {
                acknowledgeCallback(callback, "Unable to open this selection. Use /today.");
            }
        } catch (Exception exception) {
            logger.warn("Unable to replay daily scripture in chat {}", chatId, exception);
            acknowledgeCallback(callback, "Unable to open this selection. Please try /today again.");
        }
    }

    private boolean canReadInlineHistory(Long chatId, User user) throws TelegramApiException {
        if (user == null || user.getId() == null) return false;
        if (chatId > 0) return chatId.equals(user.getId());
        ChatMember member = execute(GetChatMember.builder().chatId(chatId.toString()).userId(user.getId()).build());
        return member != null && (List.of("creator", "administrator", "member").contains(member.getStatus())
                || member instanceof ChatMemberRestricted restricted && Boolean.TRUE.equals(restricted.getIsMember()));
    }

    private void handleTodayInlineQuery(InlineQuery query) {
        try {
            String[] parts = query.getQuery().trim().split("\\s+");
            Long chatId = parts.length == 2 ? dailyScriptureService.findInlineChat(parts[1]).orElse(null) : null;
            if (chatId == null || !canReadInlineHistory(chatId, query.getFrom())) {
                answerTodayInlineHint(query, "Send /today in the chat, then tap Browse inline. This list may have expired or you may no longer have access.");
                return;
            }
            int page = query.getOffset() == null || query.getOffset().isBlank() ? 0 : Integer.parseInt(query.getOffset());
            if (page < 0 || page > 10000) {
                answerTodayInlineHint(query, "Reopen /today in the chat to restart the list.");
                return;
            }
            List<DailyScripture> entries = dailyScriptureService.list(chatId, dailyScriptureService.today(), page);
            List<InlineQueryResult> results = new ArrayList<>();
            for (DailyScripture entry : entries.subList(0, Math.min(entries.size(), DailyScriptureService.PAGE_SIZE))) {
                if (entry.chunks().isEmpty()) continue;
                String preview = HtmlUtils.htmlUnescape(String.join("\n\n", entry.chunks()).replaceAll("<[^>]+>", ""))
                        .replaceAll("\\s+", " ").trim();
                if (preview.codePointCount(0, preview.length()) > 600) {
                    preview = preview.substring(0, preview.offsetByCodePoints(0, 597)) + "...";
                }
                results.add(InlineQueryResultArticle.builder().id("today_" + entry.id())
                        .title(entry.title()).description(preview)
                        .inputMessageContent(InputTextMessageContent.builder().messageText(entry.chunks().get(0))
                                .parseMode("HTML").disableWebPagePreview(true).build())
                        .replyMarkup(savedInlineKeyboard(entry, 0)).build());
            }
            execute(AnswerInlineQuery.builder().inlineQueryId(query.getId()).results(results)
                    .nextOffset(entries.size() > DailyScriptureService.PAGE_SIZE ? Integer.toString(page + 1) : "")
                    .cacheTime(0).isPersonal(true).build());
        } catch (Exception exception) {
            logger.warn("Unable to open inline scripture history", exception);
            answerTodayInlineHint(query, "Unable to open this list. Use /today in the chat. Group membership checks require the bot to have access.");
        }
    }

    private void answerTodayInlineHint(InlineQuery query, String description) {
        try {
            InlineQueryResultArticle hint = InlineQueryResultArticle.builder().id("today_help")
                    .title("Open today's scriptures from this chat").description(description)
                    .inputMessageContent(InputTextMessageContent.builder()
                            .messageText("Send /today in this chat, then tap Browse inline to choose a saved scripture.").build())
                    .build();
            execute(AnswerInlineQuery.builder().inlineQueryId(query.getId()).results(List.of(hint))
                    .cacheTime(0).isPersonal(true).nextOffset("").build());
        } catch (TelegramApiException exception) {
            logger.warn("Unable to answer inline history query", exception);
        }
    }

    private InlineKeyboardMarkup savedInlineKeyboard(DailyScripture entry, int page) {
        if (entry.chunks().size() <= 1) return null;
        List<InlineKeyboardButton> buttons = new ArrayList<>();
        if (page > 0) buttons.add(InlineKeyboardButton.builder().text("‹ Previous")
                .callbackData("today|read|" + entry.id() + "|" + (page - 1)).build());
        buttons.add(InlineKeyboardButton.builder().text((page + 1) + " / " + entry.chunks().size()).callbackData("noop").build());
        if (page + 1 < entry.chunks().size()) buttons.add(InlineKeyboardButton.builder().text("Next ›")
                .callbackData("today|read|" + entry.id() + "|" + (page + 1)).build());
        return InlineKeyboardMarkup.builder().keyboard(List.of(buttons)).build();
    }

    private void handleSavedInlinePage(CallbackQuery callback) {
        try {
            String[] parts = callback.getData().split("\\|", -1);
            if (parts.length != 4) throw new IllegalArgumentException("Invalid saved page");
            Long chatId = dailyScriptureService.findInlineChat(parts[2]).orElse(null);
            if (chatId == null || !canReadInlineHistory(chatId, callback.getFrom())
                    || callback.getInlineMessageId() == null) {
                acknowledgeCallback(callback, "This passage has expired or is no longer available to you. Use /today in the original chat.");
                return;
            }
            DailyScripture entry = dailyScriptureService.find(chatId, parts[2]).orElse(null);
            int page = Integer.parseInt(parts[3]);
            if (entry == null || page < 0 || page >= entry.chunks().size()) {
                acknowledgeCallback(callback, "This saved page is unavailable. Use /today again.");
                return;
            }
            execute(EditMessageText.builder().inlineMessageId(callback.getInlineMessageId())
                    .text(entry.chunks().get(page)).parseMode("HTML").disableWebPagePreview(true)
                    .replyMarkup(savedInlineKeyboard(entry, page)).build());
            acknowledgeCallback(callback, "Page " + (page + 1) + " of " + entry.chunks().size());
        } catch (Exception exception) {
            logger.warn("Unable to read saved inline scripture page", exception);
            acknowledgeCallback(callback, "Unable to open this page. Please try /today again.");
        }
    }

    /**
     * Handle invalid reference format
     */
    private void handleInvalidReference(Integer updateId, Chat chat, User user, Long chatId,
                                        long startTime, BotRequest request, String messageText,
                                        Instant occurredAt) {
        String errorMsg = "Please provide a valid Bible reference (e.g., John 3:16)";
        sendMessage(chatId, errorMsg);

        long responseTime = System.currentTimeMillis() - startTime;
        loggingService.logFailure(request, "Invalid reference format", responseTime);
        analyticsTrackingService.trackMessageInteraction(
                updateId, chat, user, messageText, AnalyticsEventType.VERSE_REQUEST,
                false, responseTime, null, occurredAt
        );

        logger.warn("Invalid reference in chat {}", chatId);
    }

    /**
     * Handle verse fetch failure
     */
    private void handleFetchFailure(Integer updateId, Chat chat, User user, Long chatId, BibleReference reference,
                                    long startTime, BotRequest request, String messageText, Instant occurredAt) {
        String errorMsg = "Unable to retrieve " + reference.toDisplayString() + " please check your scripture's spelling and try again";
        sendMessage(chatId, errorMsg);

        long responseTime = System.currentTimeMillis() - startTime;
        loggingService.logFailure(request, "Verse fetch failed", responseTime);
        analyticsTrackingService.trackMessageInteraction(
                updateId, chat, user, messageText, AnalyticsEventType.VERSE_REQUEST,
                false, responseTime, reference.toDisplayString(), occurredAt
        );

        logger.error("Failed to fetch verse {} for chat {}", reference.toDisplayString(), chatId);
    }

    /**
     * Handle general errors
     */
    private void handleGeneralError(Integer updateId, Chat chat, User user, Long chatId, long startTime,
                                    BotRequest request, Exception e, String messageText, Instant occurredAt) {
        String errorMsg = "Sorry, I encountered an issue. Please try again";
        sendMessage(chatId, errorMsg);

        long responseTime = System.currentTimeMillis() - startTime;
        loggingService.logFailure(request, e.getMessage(), responseTime);
        analyticsTrackingService.trackMessageInteraction(
                updateId, chat, user, messageText, AnalyticsEventType.VERSE_REQUEST,
                false, responseTime, null, occurredAt
        );

        logger.error("Error processing message in chat {}", chatId, e);
    }

    private void handleMyChatMemberUpdate(Integer updateId, ChatMemberUpdated membershipUpdate) {
        String oldStatus = membershipUpdate.getOldChatMember() != null
                ? membershipUpdate.getOldChatMember().getStatus()
                : null;
        String newStatus = membershipUpdate.getNewChatMember() != null
                ? membershipUpdate.getNewChatMember().getStatus()
                : null;

        if (!isMembershipTransitionRelevant(oldStatus, newStatus)) {
            return;
        }

        analyticsTrackingService.trackMembershipUpdate(
                updateId,
                membershipUpdate.getChat(),
                membershipUpdate.getFrom(),
                oldStatus,
                newStatus,
                toInstant(membershipUpdate.getDate())
        );

        logger.info("Bot membership changed in chat {} from {} to {}",
                membershipUpdate.getChat().getId(), oldStatus, newStatus);
    }

    private boolean isMembershipTransitionRelevant(String oldStatus, String newStatus) {
        boolean wasActive = isActiveMembershipStatus(oldStatus);
        boolean isActive = isActiveMembershipStatus(newStatus);
        return wasActive != isActive;
    }

    private boolean isActiveMembershipStatus(String status) {
        if (status == null) {
            return false;
        }
        return switch (status.toLowerCase()) {
            case "member", "administrator", "restricted" -> true;
            default -> false;
        };
    }

    private boolean isPrivateChat(Chat chat) {
        return chat != null && "private".equalsIgnoreCase(chat.getType());
    }

    private boolean isGroupChat(Chat chat) {
        if (chat == null) {
            return false;
        }
        String chatType = chat.getType();
        if ("group".equalsIgnoreCase(chatType) || "supergroup".equalsIgnoreCase(chatType)
                || "channel".equalsIgnoreCase(chatType)) {
            return true;
        }
        return chat.getId() != null && chat.getId() < 0;
    }

    private Instant toInstant(Integer telegramEpochSeconds) {
        if (telegramEpochSeconds == null || telegramEpochSeconds <= 0) {
            return Instant.now();
        }
        return Instant.ofEpochSecond(telegramEpochSeconds.longValue());
    }
}
