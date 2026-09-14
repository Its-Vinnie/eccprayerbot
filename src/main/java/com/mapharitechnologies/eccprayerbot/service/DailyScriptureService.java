package com.mapharitechnologies.eccprayerbot.service;

import com.mapharitechnologies.eccprayerbot.model.DailyScripture;
import com.mapharitechnologies.eccprayerbot.repository.DailyScriptureStore;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDate;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

@Service
public class DailyScriptureService {
    public static final int PAGE_SIZE = 8;
    private final DailyScriptureStore store;
    private final Clock clock;

    @Autowired
    public DailyScriptureService(DailyScriptureStore store,
                                  @Value("${scripture.history.time-zone:Africa/Johannesburg}") String timeZone) {
        this(store, Clock.system(ZoneId.of(timeZone)));
    }

    DailyScriptureService(DailyScriptureStore store, Clock clock) {
        this.store = store;
        this.clock = clock;
    }

    public String today() {
        return LocalDate.now(clock).toString();
    }

    public boolean isToday(Instant instant) {
        return LocalDate.ofInstant(instant, clock.getZone()).equals(LocalDate.now(clock));
    }

    public void save(Long chatId, String title, List<String> chunks) {
        save(chatId, title, chunks, "");
    }

    public void saveShared(Long chatId, String title, List<String> chunks) {
        String contentKey = String.join("\n", chunks).replaceAll("<[^>]+>", "").replaceAll("\\s+", " ").trim();
        save(chatId, title, chunks, "|" + contentKey);
    }

    private void save(Long chatId, String title, List<String> chunks, String contentKey) {
        LocalDate day = LocalDate.now(clock);
        String key = chatId + "|" + day + "|" + title.trim().toLowerCase(Locale.ROOT) + contentKey;
        String id = UUID.nameUUIDFromBytes(key.getBytes(StandardCharsets.UTF_8)).toString();
        store.deleteExpired(clock.instant());
        store.save(new DailyScripture(id, chatId, day.toString(), title, List.copyOf(chunks),
                day.plusDays(1).atStartOfDay(clock.getZone()).toInstant()));
    }

    public List<DailyScripture> list(Long chatId, String day, int page) {
        if (!today().equals(day) || page < 0 || page > 10000) {
            return List.of();
        }
        store.deleteExpired(clock.instant());
        return store.list(chatId, day, page * PAGE_SIZE, PAGE_SIZE + 1);
    }

    public Optional<DailyScripture> find(Long chatId, String id) {
        return store.find(chatId, today(), id);
    }

    public Optional<Long> findInlineChat(String entryId) {
        if (entryId == null || !entryId.matches("[a-f0-9]{8}(?:-[a-f0-9]{4}){3}-[a-f0-9]{12}")) {
            return Optional.empty();
        }
        return store.findChatId(entryId, today());
    }
}
