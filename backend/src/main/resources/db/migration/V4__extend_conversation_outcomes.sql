ALTER TABLE conversation DROP CONSTRAINT ck_conversation_workflow_status;
ALTER TABLE conversation ADD CONSTRAINT ck_conversation_workflow_status CHECK (
    workflow_status IN ('ACTIVE', 'AWAITING_DATE', 'AWAITING_SLOT', 'AWAITING_CONFIRMATION',
        'AWAITING_RTO_CONFIRMATION', 'AWAITING_PREPAID_CONFIRMATION',
        'COMPLETED', 'STOP_PENDING', 'STOPPED')
);
