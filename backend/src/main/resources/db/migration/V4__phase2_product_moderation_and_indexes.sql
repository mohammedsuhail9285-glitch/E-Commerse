-- Phase 2: Add product moderation columns and multi-seller storefront query indexes.
-- Existing ShopSphere 1.0 / ShopSphere Direct products default cleanly to APPROVED.

ALTER TABLE products ADD COLUMN IF NOT EXISTS approval_status VARCHAR(32) NOT NULL DEFAULT 'APPROVED';
ALTER TABLE products ADD COLUMN IF NOT EXISTS moderation_reason VARCHAR(500);
ALTER TABLE products ADD COLUMN IF NOT EXISTS moderated_by_admin_id BIGINT;
ALTER TABLE products ADD COLUMN IF NOT EXISTS moderated_at TIMESTAMP(6) WITH TIME ZONE;
ALTER TABLE products ADD COLUMN IF NOT EXISTS submitted_for_review_at TIMESTAMP(6) WITH TIME ZONE;

ALTER TABLE products
    ADD CONSTRAINT fk_products_moderated_by_admin FOREIGN KEY (moderated_by_admin_id) REFERENCES users (id);

ALTER TABLE products
    ADD CONSTRAINT products_approval_status_check CHECK (
        approval_status IN ('PENDING_REVIEW', 'APPROVED', 'REJECTED')
    );

CREATE INDEX IF NOT EXISTS idx_products_approval_active ON products (approval_status, active);
CREATE INDEX IF NOT EXISTS idx_products_seller_approval_active ON products (seller_id, approval_status, active);
CREATE INDEX IF NOT EXISTS idx_products_moderated_by_admin ON products (moderated_by_admin_id);
