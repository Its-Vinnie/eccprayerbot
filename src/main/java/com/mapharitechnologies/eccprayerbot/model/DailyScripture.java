package com.mapharitechnologies.eccprayerbot.model;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.util.List;

@Document(collection = "daily_scriptures")
@CompoundIndex(name = "chat_day_title", def = "{'chatId': 1, 'day': 1, 'title': 1, '_id': 1}")
public record DailyScripture(
        @Id String id,
        Long chatId,
        String day,
        String title,
        List<String> chunks,
        @Indexed(expireAfter = "0s") Instant expiresAt) {
}
