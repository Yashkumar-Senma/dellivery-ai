ALTER TABLE conversation ADD CONSTRAINT uq_conversation_tenant_id UNIQUE (tenant_id, id);

ALTER TABLE conversation ADD COLUMN workflow_status VARCHAR(32) NOT NULL DEFAULT 'ACTIVE';
ALTER TABLE conversation ADD COLUMN pending_attempt_date DATE;
ALTER TABLE conversation ADD COLUMN pending_attempt_slot VARCHAR(16);

ALTER TABLE conversation ADD CONSTRAINT ck_conversation_workflow_status CHECK (
    workflow_status IN ('ACTIVE', 'AWAITING_DATE', 'AWAITING_SLOT', 'AWAITING_CONFIRMATION', 'COMPLETED')
);
ALTER TABLE conversation ADD CONSTRAINT ck_conversation_pending_slot CHECK (
    pending_attempt_slot IS NULL OR pending_attempt_slot IN ('morning', 'afternoon', 'evening')
);

CREATE TABLE conversation_message (
    id UUID PRIMARY KEY,
    tenant_id VARCHAR(64) NOT NULL,
    conversation_id UUID NOT NULL,
    message_id VARCHAR(128) NOT NULL,
    role VARCHAR(16) NOT NULL,
    content TEXT NOT NULL,
    intent VARCHAR(32),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT fk_message_conversation FOREIGN KEY (tenant_id, conversation_id)
        REFERENCES conversation (tenant_id, id),
    CONSTRAINT uq_message_idempotency UNIQUE (tenant_id, conversation_id, message_id, role),
    CONSTRAINT ck_message_role CHECK (role IN ('USER', 'ASSISTANT'))
);

CREATE INDEX ix_message_conversation_created ON conversation_message (tenant_id, conversation_id, created_at, id);
