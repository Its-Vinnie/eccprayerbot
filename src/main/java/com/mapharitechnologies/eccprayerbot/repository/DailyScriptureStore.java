package com.mapharitechnologies.eccprayerbot.repository;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mapharitechnologies.eccprayerbot.model.DailyScripture;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Repository
public class DailyScriptureStore {
    private final Optional<NamedParameterJdbcTemplate> jdbc;
    private final Optional<MongoTemplate> mongo;
    private final ObjectMapper mapper;

    public DailyScriptureStore(Optional<NamedParameterJdbcTemplate> jdbc,
                               Optional<MongoTemplate> mongo, ObjectMapper mapper) {
        this.jdbc = jdbc;
        this.mongo = mongo;
        this.mapper = mapper;
    }

    public void save(DailyScripture scripture) {
        if (jdbc.isPresent()) {
            jdbc.get().update("""
                    INSERT INTO daily_scriptures (id, chat_id, day, title, chunks, expires_at)
                    VALUES (:id, :chat, :day, :title, :chunks, :expires)
                    ON CONFLICT (id) DO UPDATE SET chunks = EXCLUDED.chunks, title = EXCLUDED.title
                    """, Map.of("id", scripture.id(), "chat", scripture.chatId(), "day", scripture.day(),
                    "title", scripture.title(), "chunks", encode(scripture.chunks()),
                    "expires", Timestamp.from(scripture.expiresAt())));
        } else {
            mongo().save(scripture);
        }
    }

    public List<DailyScripture> list(Long chatId, String day, int offset, int limit) {
        if (jdbc.isPresent()) {
            return jdbc.get().query("""
                    SELECT * FROM daily_scriptures WHERE chat_id = :chat AND day = :day
                    ORDER BY title, id LIMIT :limit OFFSET :offset
                    """, Map.of("chat", chatId, "day", day, "limit", limit, "offset", offset),
                    (row, rowNumber) -> new DailyScripture(row.getString("id"), row.getLong("chat_id"),
                            row.getString("day"), row.getString("title"), decode(row.getString("chunks")),
                            row.getTimestamp("expires_at").toInstant()));
        }
        return mongo().find(Query.query(scope(chatId, day)).with(Sort.by("title", "id"))
                .skip(offset).limit(limit), DailyScripture.class);
    }

    public Optional<DailyScripture> find(Long chatId, String day, String id) {
        if (jdbc.isPresent()) {
            return jdbc.get().query("""
                    SELECT * FROM daily_scriptures WHERE chat_id = :chat AND day = :day AND id = :id
                    """, Map.of("chat", chatId, "day", day, "id", id),
                    (row, rowNumber) -> new DailyScripture(row.getString("id"), row.getLong("chat_id"),
                            row.getString("day"), row.getString("title"), decode(row.getString("chunks")),
                            row.getTimestamp("expires_at").toInstant())).stream().findFirst();
        }
        return Optional.ofNullable(mongo().findOne(Query.query(scope(chatId, day).and("id").is(id)), DailyScripture.class));
    }

    public void deleteExpired(Instant now) {
        if (jdbc.isPresent()) {
            jdbc.get().update("DELETE FROM daily_scriptures WHERE expires_at <= :now", Map.of("now", Timestamp.from(now)));
        } else {
            mongo().remove(Query.query(Criteria.where("expiresAt").lte(now)), DailyScripture.class);
        }
    }

    public Optional<Long> findChatId(String id, String day) {
        if (jdbc.isPresent()) {
            return jdbc.get().query("SELECT chat_id FROM daily_scriptures WHERE id = :id AND day = :day",
                    Map.of("id", id, "day", day), (row, rowNumber) -> row.getLong("chat_id"))
                    .stream().findFirst();
        }
        Query query = Query.query(Criteria.where("id").is(id).and("day").is(day));
        query.fields().include("chatId");
        DailyScripture entry = mongo().findOne(query, DailyScripture.class);
        return Optional.ofNullable(entry).map(DailyScripture::chatId);
    }

    private Criteria scope(Long chatId, String day) {
        return Criteria.where("chatId").is(chatId).and("day").is(day);
    }

    private MongoTemplate mongo() {
        return mongo.orElseThrow(() -> new IllegalStateException("Scripture history requires PostgreSQL or MongoDB"));
    }

    private String encode(List<String> chunks) {
        try {
            return mapper.writeValueAsString(chunks);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Unable to encode saved scripture", exception);
        }
    }

    private List<String> decode(String chunks) {
        try {
            return mapper.readValue(chunks, new TypeReference<List<String>>() {});
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Unable to read saved scripture", exception);
        }
    }
}
