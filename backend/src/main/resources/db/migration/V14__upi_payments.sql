-- Pro is paid by UPI to the owner's own business QR (gateways refuse job-search businesses). The payer types the
-- 12-digit UTR; the owner checks the money arrived and approves. payment_id (UNIQUE) holds the UTR, so one UTR can
-- unlock only one order. Statuses: CREATED → CLAIMED → PAID or REJECTED.
ALTER TABLE payments ADD COLUMN claimed_at  TIMESTAMPTZ;
ALTER TABLE payments ADD COLUMN reviewed_by VARCHAR(320);
CREATE INDEX idx_payments_claimed ON payments (claimed_at) WHERE status = 'CLAIMED';
