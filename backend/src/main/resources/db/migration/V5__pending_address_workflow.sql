ALTER TABLE conversation ADD COLUMN pending_address_line1 VARCHAR(500);
ALTER TABLE conversation ADD COLUMN pending_address_city VARCHAR(500);
ALTER TABLE conversation ADD COLUMN pending_address_pincode VARCHAR(500);
ALTER TABLE conversation ADD COLUMN pending_address_landmark VARCHAR(500);

ALTER TABLE conversation DROP CONSTRAINT ck_conversation_workflow_status;
ALTER TABLE conversation ADD CONSTRAINT ck_conversation_workflow_status CHECK (
    workflow_status IN ('ACTIVE', 'AWAITING_DATE', 'AWAITING_SLOT', 'AWAITING_CONFIRMATION',
        'AWAITING_RTO_CONFIRMATION', 'AWAITING_PREPAID_CONFIRMATION',
        'AWAITING_ADDRESS', 'AWAITING_ADDRESS_CONFIRMATION',
        'COMPLETED', 'STOP_PENDING', 'STOPPED')
);
