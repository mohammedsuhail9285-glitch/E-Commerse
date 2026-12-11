CREATE TABLE return_policies (
    id BIGSERIAL PRIMARY KEY,
    scope VARCHAR(16) NOT NULL,
    scope_key VARCHAR(160) NOT NULL UNIQUE,
    category VARCHAR(80),
    product_id BIGINT REFERENCES products(id),
    eligible BOOLEAN NOT NULL DEFAULT TRUE,
    change_of_mind_allowed BOOLEAN NOT NULL DEFAULT TRUE,
    condition_requirements VARCHAR(1000) NOT NULL,
    updated_by_user_id BIGINT NOT NULL REFERENCES users(id),
    updated_at TIMESTAMP(6) WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT ck_return_policies_scope CHECK (scope IN ('GLOBAL', 'CATEGORY', 'PRODUCT')),
    CONSTRAINT ck_return_policies_target CHECK (
        (scope = 'GLOBAL' AND category IS NULL AND product_id IS NULL) OR
        (scope = 'CATEGORY' AND category IS NOT NULL AND product_id IS NULL) OR
        (scope = 'PRODUCT' AND category IS NULL AND product_id IS NOT NULL)
    )
);

CREATE TABLE return_requests (
    id BIGSERIAL PRIMARY KEY,
    seller_order_id BIGINT NOT NULL REFERENCES seller_orders(id),
    customer_user_id BIGINT NOT NULL REFERENCES users(id),
    reason VARCHAR(32) NOT NULL,
    description VARCHAR(1000) NOT NULL,
    status VARCHAR(24) NOT NULL DEFAULT 'REQUESTED',
    admin_decision_reason VARCHAR(1000),
    decided_by_user_id BIGINT REFERENCES users(id),
    decided_at TIMESTAMP(6) WITH TIME ZONE,
    received_at TIMESTAMP(6) WITH TIME ZONE,
    inspected_at TIMESTAMP(6) WITH TIME ZONE,
    inspection_notes VARCHAR(1000),
    created_at TIMESTAMP(6) WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP(6) WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT ck_return_requests_reason CHECK (reason IN ('DAMAGED', 'DEFECTIVE', 'INCORRECT', 'CHANGE_OF_MIND')),
    CONSTRAINT ck_return_requests_status CHECK (status IN ('REQUESTED', 'APPROVED', 'REJECTED', 'RECEIVED', 'INSPECTED', 'REFUND_PENDING', 'REFUNDED', 'CLOSED', 'CANCELLED')),
    CONSTRAINT ck_return_requests_decision CHECK ((status = 'REQUESTED' AND decided_by_user_id IS NULL AND decided_at IS NULL) OR status <> 'REQUESTED')
);
CREATE INDEX idx_return_requests_customer_created ON return_requests(customer_user_id, created_at DESC);
CREATE INDEX idx_return_requests_seller_order ON return_requests(seller_order_id, created_at DESC);
CREATE INDEX idx_return_requests_status_created ON return_requests(status, created_at DESC);

CREATE TABLE return_request_items (
    id BIGSERIAL PRIMARY KEY,
    return_request_id BIGINT NOT NULL REFERENCES return_requests(id),
    order_item_id BIGINT NOT NULL REFERENCES order_items(id),
    quantity INTEGER NOT NULL,
    requested_refund_amount NUMERIC(12,2) NOT NULL,
    CONSTRAINT ck_return_request_items_quantity CHECK (quantity > 0),
    CONSTRAINT ck_return_request_items_amount CHECK (requested_refund_amount > 0),
    CONSTRAINT uk_return_request_items_request_item UNIQUE (return_request_id, order_item_id)
);

CREATE TABLE refunds (
    id BIGSERIAL PRIMARY KEY,
    return_request_id BIGINT NOT NULL UNIQUE REFERENCES return_requests(id),
    amount NUMERIC(12,2) NOT NULL,
    method VARCHAR(24) NOT NULL,
    status VARCHAR(24) NOT NULL,
    provider_refund_id VARCHAR(100) UNIQUE,
    idempotency_key VARCHAR(160) NOT NULL UNIQUE,
    evidence_reference VARCHAR(200),
    failure_reason VARCHAR(500),
    initiated_by_user_id BIGINT NOT NULL REFERENCES users(id),
    confirmed_by_user_id BIGINT REFERENCES users(id),
    initiated_at TIMESTAMP(6) WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    confirmed_at TIMESTAMP(6) WITH TIME ZONE,
    CONSTRAINT ck_refunds_amount CHECK (amount > 0),
    CONSTRAINT ck_refunds_method CHECK (method IN ('RAZORPAY', 'COD_MANUAL')),
    CONSTRAINT ck_refunds_status CHECK (status IN ('PENDING', 'PROCESSING', 'PROCESSED', 'FAILED', 'UNKNOWN'))
);
ALTER TABLE seller_earnings_ledger ADD COLUMN refund_id BIGINT UNIQUE REFERENCES refunds(id);

CREATE TABLE return_request_events (
    id BIGSERIAL PRIMARY KEY,
    return_request_id BIGINT NOT NULL REFERENCES return_requests(id),
    actor_user_id BIGINT NOT NULL REFERENCES users(id),
    event_type VARCHAR(32) NOT NULL,
    reason VARCHAR(1000) NOT NULL,
    created_at TIMESTAMP(6) WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX idx_return_events_request_created ON return_request_events(return_request_id, created_at);
