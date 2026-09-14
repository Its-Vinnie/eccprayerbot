package com.mapharitechnologies.eccprayerbot.util;

import org.springframework.web.util.HtmlUtils;
import org.telegram.telegrambots.meta.api.objects.Message;
import org.telegram.telegrambots.meta.api.objects.MessageEntity;

import java.util.List;
import java.util.Map;
import java.util.TreeSet;

public final class TelegramTextSnapshot {
    private static final Map<String, String> TAGS = Map.of(
            "bold", "b", "italic", "i", "underline", "u", "strikethrough", "s",
            "code", "code", "pre", "pre", "spoiler", "tg-spoiler");

    private TelegramTextSnapshot() {}

    public static String toHtml(Message message) {
        String text = message.hasText() ? message.getText() : message.getCaption();
        if (text == null) return "";
        List<MessageEntity> entities = message.hasText() ? message.getEntities() : message.getCaptionEntities();
        if (entities == null) entities = List.of();
        TreeSet<Integer> boundaries = new TreeSet<>(List.of(0, text.length()));
        for (MessageEntity entity : entities) {
            if (TAGS.containsKey(entity.getType()) && entity.getOffset() >= 0
                    && entity.getOffset() + entity.getLength() <= text.length()) {
                boundaries.add(entity.getOffset());
                boundaries.add(entity.getOffset() + entity.getLength());
            }
        }
        StringBuilder html = new StringBuilder();
        int start = 0;
        for (int end : boundaries) {
            if (end == start) continue;
            StringBuilder closing = new StringBuilder();
            for (MessageEntity entity : entities) {
                String tag = TAGS.get(entity.getType());
                if (tag != null && entity.getOffset() <= start
                        && entity.getOffset() + entity.getLength() >= end) {
                    html.append('<').append(tag).append('>');
                    closing.insert(0, "</" + tag + ">");
                }
            }
            html.append(HtmlUtils.htmlEscape(text.substring(start, end), "UTF-8")).append(closing);
            start = end;
        }
        return html.toString();
    }
}
