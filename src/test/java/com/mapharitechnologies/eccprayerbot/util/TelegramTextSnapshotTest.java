package com.mapharitechnologies.eccprayerbot.util;

import org.junit.jupiter.api.Test;
import org.telegram.telegrambots.meta.api.objects.Message;
import org.telegram.telegrambots.meta.api.objects.MessageEntity;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TelegramTextSnapshotTest {
    @Test
    void preservesBoldNumbersBlankLinesAndEscapedText() {
        Message message = new Message();
        message.setText("John 1 📖\n\n1 A & B\n\n2 <sample>");
        message.setEntities(List.of(bold(0, 6), bold(11, 1), bold(20, 1)));
        assertEquals("<b>John 1</b> 📖\n\n<b>1</b> A &amp; B\n\n<b>2</b> &lt;sample&gt;",
                TelegramTextSnapshot.toHtml(message));
    }

    private MessageEntity bold(int offset, int length) {
        MessageEntity entity = new MessageEntity();
        entity.setType("bold");
        entity.setOffset(offset);
        entity.setLength(length);
        return entity;
    }

    @Test
    void preservesCaptionTextAndEntities() {
        Message message = new Message();
        message.setCaption("John 3:16\n\nSample & text.");
        message.setCaptionEntities(List.of(bold(0, 9)));
        assertEquals("<b>John 3:16</b>\n\nSample &amp; text.", TelegramTextSnapshot.toHtml(message));
    }
}
