ALTER TABLE payments
    ADD COLUMN version BIGINT NOT NULL DEFAULT 0;

CREATE TABLE payment_audit_logs (
    id UUID PRIMARY KEY,
    payment_id UUID NOT NULL,
    event_type VARCHAR(60) NOT NULL,
    previous_status VARCHAR(50),
    new_status VARCHAR(50),
    actor VARCHAR(100) NOT NULL,
    details TEXT,
    created_at TIMESTAMP NOT NULL,
    CONSTRAINT fk_payment_audit_logs_payment_id FOREIGN KEY (payment_id) REFERENCES payments (id)
);

CREATE INDEX idx_payment_audit_logs_payment_id ON payment_audit_logs(payment_id);
CREATE INDEX idx_payment_audit_logs_created_at ON payment_audit_logs(created_at);
