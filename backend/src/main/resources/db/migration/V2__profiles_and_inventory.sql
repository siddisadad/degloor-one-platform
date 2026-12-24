-- Additive migration; retain every V1 business, account and catalogue record.
CREATE TABLE addresses (
    id uuid PRIMARY KEY,
    user_id uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    city_id uuid NOT NULL REFERENCES cities(id),
    label varchar(50) NOT NULL,
    recipient_name varchar(100) NOT NULL,
    phone varchar(10) NOT NULL CHECK (phone ~ '^[6-9][0-9]{9}$'),
    line1 varchar(250) NOT NULL,
    line2 varchar(250) NOT NULL DEFAULT '',
    area varchar(100) NOT NULL,
    postal_code varchar(6) NOT NULL CHECK (postal_code ~ '^[1-9][0-9]{5}$'),
    is_default boolean NOT NULL DEFAULT false,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX addresses_user_id ON addresses(user_id);
CREATE UNIQUE INDEX addresses_one_default ON addresses(user_id) WHERE is_default;
ALTER TABLE businesses ADD COLUMN public_phone varchar(10) CHECK (public_phone IS NULL OR public_phone ~ '^[6-9][0-9]{9}$');
ALTER TABLE businesses ADD COLUMN opening_hours varchar(200) NOT NULL DEFAULT '';
ALTER TABLE products ADD COLUMN sku varchar(60);
ALTER TABLE products ADD COLUMN variant_label varchar(80) NOT NULL DEFAULT '';
ALTER TABLE products ADD COLUMN stock_quantity integer CHECK (stock_quantity IS NULL OR stock_quantity BETWEEN 0 AND 1000000);
ALTER TABLE products ADD CONSTRAINT products_quantity_matches_availability CHECK (stock_quantity IS NULL OR in_stock = (stock_quantity > 0));
CREATE UNIQUE INDEX products_unique_sku ON products(business_id, lower(sku)) WHERE sku IS NOT NULL;
