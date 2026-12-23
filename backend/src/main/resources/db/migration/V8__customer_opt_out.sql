CREATE TABLE customer_opt_out (
    id UUID PRIMARY KEY,
    tenant_id VARCHAR(128) NOT NULL,
    customer_key VARCHAR(64) NOT NULL,
    opted_out_at TIMESTAMP WITH TIME ZONE NOT NULL,
    source_conversation_id UUID NOT NULL,

    CONSTRAINT uk_customer_opt_out
        UNIQUE (tenant_id, customer_key)
);