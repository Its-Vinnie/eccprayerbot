CREATE TABLE daily_scriptures (
    id VARCHAR(36) PRIMARY KEY,
    chat_id BIGINT NOT NULL,
    day VARCHAR(10) NOT NULL,
    title TEXT NOT NULL,
    chunks TEXT NOT NULL,
    expires_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX daily_scriptures_chat_day_idx ON daily_scriptures (chat_id, day, title, id);
CREATE INDEX daily_scriptures_expiry_idx ON daily_scriptures (expires_at);

ALTER TABLE daily_scriptures ENABLE ROW LEVEL SECURITY;
