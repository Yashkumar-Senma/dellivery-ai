CREATE TABLE customer_chat_session (
    id UUID PRIMARY KEY,
    tenant_id VARCHAR(64) NOT NULL,
    conversation_id UUID NOT NULL,
    token_hash VARCHAR(64) NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    expires_at TIMESTAMP WITH TIME ZONE NOT NULL,
    revoked_at TIMESTAMP WITH TIME ZONE,

    CONSTRAINT uq_customer_chat_token UNIQUE (token_hash),

    CONSTRAINT fk_customer_chat_conversation
        FOREIGN KEY (conversation_id)
        REFERENCES conversation(id)
);

CREATE INDEX idx_customer_chat_conversation
    ON customer_chat_session(tenant_id, conversation_id);