CREATE TABLE tenant (
    tenant_id VARCHAR(64) PRIMARY KEY,
    display_name VARCHAR(160) NOT NULL,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT ck_tenant_id_length CHECK (length(tenant_id) BETWEEN 2 AND 64)
);

CREATE TABLE shipment (
    id UUID PRIMARY KEY,
    tenant_id VARCHAR(64) NOT NULL,
    awb VARCHAR(128) NOT NULL,
    brand VARCHAR(160),
    status VARCHAR(80),
    payment_mode VARCHAR(32),
    cod_amount NUMERIC(14, 2),
    address_data TEXT,
    next_attempt_data TEXT,
    opted_out BOOLEAN,
    first_seen_at TIMESTAMP WITH TIME ZONE NOT NULL,
    last_seen_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT fk_shipment_tenant FOREIGN KEY (tenant_id) REFERENCES tenant (tenant_id),
    CONSTRAINT uq_shipment_tenant_awb UNIQUE (tenant_id, awb),
    CONSTRAINT uq_shipment_tenant_id UNIQUE (tenant_id, id)
);

CREATE TABLE ndr_case (
    id UUID PRIMARY KEY,
    tenant_id VARCHAR(64) NOT NULL,
    ndr_id VARCHAR(128) NOT NULL,
    shipment_id UUID NOT NULL,
    brand VARCHAR(160),
    reason_code VARCHAR(128),
    courier_remark TEXT,
    attempt_no INTEGER,
    attempted_at TIMESTAMP WITH TIME ZONE,
    payment_mode VARCHAR(32),
    cod_amount NUMERIC(14, 2),
    customer_data TEXT,
    address_data TEXT,
    items_data TEXT,
    first_seen_at TIMESTAMP WITH TIME ZONE NOT NULL,
    last_seen_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT fk_ndr_tenant FOREIGN KEY (tenant_id) REFERENCES tenant (tenant_id),
    CONSTRAINT fk_ndr_shipment FOREIGN KEY (tenant_id, shipment_id) REFERENCES shipment (tenant_id, id),
    CONSTRAINT uq_ndr_tenant_ndr_id UNIQUE (tenant_id, ndr_id),
    CONSTRAINT uq_ndr_tenant_id UNIQUE (tenant_id, id),
    CONSTRAINT ck_ndr_attempt_no CHECK (attempt_no IS NULL OR attempt_no >= 0)
);

CREATE TABLE conversation (
    id UUID PRIMARY KEY,
    tenant_id VARCHAR(64) NOT NULL,
    ndr_case_id UUID NOT NULL,
    state VARCHAR(24) NOT NULL DEFAULT 'OPEN',
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT fk_conversation_ndr FOREIGN KEY (tenant_id, ndr_case_id) REFERENCES ndr_case (tenant_id, id),
    CONSTRAINT uq_conversation_tenant_ndr UNIQUE (tenant_id, ndr_case_id),
    CONSTRAINT ck_conversation_state CHECK (state IN ('OPEN', 'CLOSED'))
);

CREATE TABLE shipment_timeline_event (
    id UUID PRIMARY KEY,
    tenant_id VARCHAR(64) NOT NULL,
    shipment_id UUID NOT NULL,
    event_key VARCHAR(256) NOT NULL,
    event_type VARCHAR(80) NOT NULL,
    description TEXT,
    occurred_at TIMESTAMP WITH TIME ZONE,
    source_ndr_id VARCHAR(128),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT fk_timeline_shipment FOREIGN KEY (tenant_id, shipment_id) REFERENCES shipment (tenant_id, id),
    CONSTRAINT uq_timeline_tenant_event UNIQUE (tenant_id, shipment_id, event_key)
);

CREATE TABLE persistent_idempotency_key (
    id UUID PRIMARY KEY,
    tenant_id VARCHAR(64) NOT NULL,
    idempotency_key VARCHAR(200) NOT NULL,
    action_type VARCHAR(48) NOT NULL,
    payload_hash VARCHAR(64) NOT NULL,
    state VARCHAR(24) NOT NULL DEFAULT 'PENDING',
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT fk_idempotency_tenant FOREIGN KEY (tenant_id) REFERENCES tenant (tenant_id),
    CONSTRAINT uq_idempotency_tenant_key UNIQUE (tenant_id, idempotency_key),
    CONSTRAINT ck_idempotency_state CHECK (state IN ('PENDING', 'SUCCEEDED', 'FAILED'))
);

CREATE INDEX ix_tenant_active ON tenant (active);
CREATE INDEX ix_ndr_tenant_attempted ON ndr_case (tenant_id, attempted_at DESC);
CREATE INDEX ix_timeline_tenant_time ON shipment_timeline_event (tenant_id, occurred_at DESC);
