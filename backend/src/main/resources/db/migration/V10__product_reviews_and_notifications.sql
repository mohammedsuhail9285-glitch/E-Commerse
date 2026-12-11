CREATE TABLE product_reviews (
    id BIGSERIAL PRIMARY KEY,
    product_id BIGINT NOT NULL REFERENCES products(id),
    seller_id BIGINT NOT NULL REFERENCES sellers(id),
    customer_user_id BIGINT NOT NULL REFERENCES users(id),
    order_item_id BIGINT NOT NULL UNIQUE REFERENCES order_items(id),
    rating INTEGER NOT NULL,
    title VARCHAR(120) NOT NULL,
    body VARCHAR(2000) NOT NULL,
    status VARCHAR(24) NOT NULL DEFAULT 'PENDING',
    moderation_note VARCHAR(500),
    moderated_by_user_id BIGINT REFERENCES users(id),
    moderated_at TIMESTAMP(6) WITH TIME ZONE,
    revision INTEGER NOT NULL DEFAULT 1,
    created_at TIMESTAMP(6) WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP(6) WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT ck_product_reviews_rating CHECK (rating BETWEEN 1 AND 5),
    CONSTRAINT ck_product_reviews_status CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED', 'REMOVED', 'DELETED')),
    CONSTRAINT ck_product_reviews_revision CHECK (revision > 0)
);
CREATE INDEX idx_product_reviews_product_status_created
    ON product_reviews(product_id, status, created_at DESC);
CREATE INDEX idx_product_reviews_seller_status_created
    ON product_reviews(seller_id, status, created_at DESC);
CREATE INDEX idx_product_reviews_customer_updated
    ON product_reviews(customer_user_id, updated_at DESC);

CREATE TABLE notifications (
    id BIGSERIAL PRIMARY KEY,
    recipient_user_id BIGINT NOT NULL REFERENCES users(id),
    event_key VARCHAR(180) NOT NULL,
    category VARCHAR(24) NOT NULL,
    title VARCHAR(120) NOT NULL,
    message VARCHAR(500) NOT NULL,
    target_url VARCHAR(500),
    created_at TIMESTAMP(6) WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    read_at TIMESTAMP(6) WITH TIME ZONE,
    CONSTRAINT uk_notifications_recipient_event UNIQUE (recipient_user_id, event_key),
    CONSTRAINT ck_notifications_category CHECK (
        category IN ('ORDER', 'PAYMENT', 'FULFILLMENT', 'RETURN', 'REFUND', 'REVIEW')
    )
);
CREATE INDEX idx_notifications_recipient_created
    ON notifications(recipient_user_id, created_at DESC);
CREATE INDEX idx_notifications_recipient_unread
    ON notifications(recipient_user_id, read_at, created_at DESC);
