ALTER TABLE customer_chat_session
    ADD COLUMN message_window_started_at
    TIMESTAMP WITH TIME ZONE;

ALTER TABLE customer_chat_session
    ADD COLUMN message_window_count
    INTEGER DEFAULT 0 NOT NULL;