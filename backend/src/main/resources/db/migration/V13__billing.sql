-- NoScamBro Pro: a ₹79 pass for 30 days, paid through Razorpay. Nothing renews by itself.
CREATE TABLE payments (
    id           BIGSERIAL    PRIMARY KEY,
    -- Kept for tax records after an account is deleted, without the person.
    user_id      UUID         REFERENCES users (id) ON DELETE SET NULL,
    order_id     VARCHAR(64)  NOT NULL UNIQUE,
    payment_id   VARCHAR(64)  UNIQUE,
    amount       INT          NOT NULL,
    currency     VARCHAR(3)   NOT NULL,
    status       VARCHAR(16)  NOT NULL,
    days         INT          NOT NULL,
    live         BOOLEAN      NOT NULL,
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT now(),
    paid_at      TIMESTAMPTZ
);
CREATE INDEX idx_payments_user ON payments (user_id, created_at DESC);

ALTER TABLE users ADD COLUMN pro_until TIMESTAMPTZ;
