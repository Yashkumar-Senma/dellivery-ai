ALTER TABLE conversation
    ADD CONSTRAINT uq_conversation_tenant_session
    UNIQUE (tenant_id, id);

ALTER TABLE customer_chat_session
    ADD CONSTRAINT fk_customer_chat_tenant_conversation
    FOREIGN KEY (tenant_id, conversation_id)
    REFERENCES conversation (tenant_id, id);