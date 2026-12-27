-- Preserve historic migrations; derive totals from immutable checkout snapshots.
UPDATE orders SET total = subtotal - discount_amount + delivery_fee WHERE total IS NULL;
ALTER TABLE orders
  MODIFY total DECIMAL(16,2) NOT NULL,
  ADD CONSTRAINT orders_total_matches_snapshot CHECK (total = subtotal - discount_amount + delivery_fee AND total >= 0);

-- MySQL unique indexes allow multiple NULLs. Enforce the intended partial uniqueness.
-- Existing duplicates fail the migration rather than being silently deleted.
ALTER TABLE featured_placements
  ADD UNIQUE INDEX featured_business_only ((CASE WHEN product_id IS NULL THEN business_id ELSE NULL END));
ALTER TABLE addresses
  ADD UNIQUE INDEX addresses_single_default ((CASE WHEN is_default THEN user_id ELSE NULL END));
