ALTER TABLE conversation
    ADD COLUMN reminder_sent_at TIMESTAMP WITH TIME ZONE;

ALTER TABLE conversation
    ADD COLUMN human_takeover BOOLEAN DEFAULT FALSE NOT NULL;

ALTER TABLE conversation
    ADD COLUMN human_takeover_at TIMESTAMP WITH TIME ZONE;

ALTER TABLE conversation
    ADD COLUMN last_customer_message_at TIMESTAMP WITH TIME ZONE;