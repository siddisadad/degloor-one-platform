-- Additive marketplace schema; existing catalogue rows retain their original behaviour.
ALTER TABLE products ADD COLUMN variant_group varchar(100) NOT NULL DEFAULT '';
ALTER TABLE products ADD CONSTRAINT products_group_requires_label CHECK (variant_group = '' OR variant_label <> '');
CREATE UNIQUE INDEX products_variant_group_label ON products(business_id,lower(variant_group),lower(variant_label)) WHERE variant_group <> '';
CREATE TABLE product_images (
    product_id uuid PRIMARY KEY REFERENCES products(id) ON DELETE CASCADE,
    media_type varchar(30) NOT NULL CHECK (media_type IN ('image/jpeg','image/png')),
    content bytea NOT NULL CHECK (octet_length(content) BETWEEN 1 AND 2097152),
    updated_at timestamptz NOT NULL DEFAULT now()
);
CREATE TABLE carts (
    user_id uuid PRIMARY KEY REFERENCES users(id) ON DELETE CASCADE,
    updated_at timestamptz NOT NULL DEFAULT now()
);
CREATE TABLE cart_items (
    id uuid PRIMARY KEY,
    user_id uuid NOT NULL REFERENCES carts(user_id) ON DELETE CASCADE,
    product_id uuid NOT NULL REFERENCES products(id),
    quantity integer NOT NULL CHECK (quantity BETWEEN 1 AND 99),
    UNIQUE (user_id,product_id)
);
CREATE TABLE orders (
    id uuid PRIMARY KEY,
    customer_id uuid NOT NULL REFERENCES users(id),
    business_id uuid NOT NULL REFERENCES businesses(id),
    business_name varchar(150) NOT NULL,
    customer_name varchar(100) NOT NULL,
    fulfillment varchar(20) NOT NULL CHECK (fulfillment IN ('DELIVERY','PICKUP')),
    address_snapshot jsonb,
    subtotal numeric(16,2) NOT NULL CHECK (subtotal>=0),
    status varchar(30) NOT NULL CHECK (status IN ('PLACED','ACCEPTED','PREPARING','READY','OUT_FOR_DELIVERY','COMPLETED','CANCELLED')),
    idempotency_key uuid NOT NULL,
    request_fingerprint varchar(64) NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    UNIQUE (customer_id,idempotency_key),
    CHECK ((fulfillment='DELIVERY') = (address_snapshot IS NOT NULL))
);
CREATE INDEX orders_customer ON orders(customer_id,created_at DESC,id);
CREATE INDEX orders_business ON orders(business_id,created_at DESC,id);
CREATE TABLE order_items (
    id uuid PRIMARY KEY,
    order_id uuid NOT NULL REFERENCES orders(id),
    product_id uuid NOT NULL REFERENCES products(id),
    product_name varchar(150) NOT NULL,
    variant_label varchar(80) NOT NULL DEFAULT '',
    unit_price numeric(12,2) NOT NULL CHECK (unit_price>=0),
    quantity integer NOT NULL CHECK (quantity BETWEEN 1 AND 99),
    reserved_stock boolean NOT NULL,
    UNIQUE(order_id,product_id)
);
CREATE INDEX order_items_product ON order_items(product_id);
CREATE TABLE order_status_history (
    id uuid PRIMARY KEY,
    order_id uuid NOT NULL REFERENCES orders(id),
    actor_id uuid NOT NULL REFERENCES users(id),
    status varchar(30) NOT NULL CHECK (status IN ('PLACED','ACCEPTED','PREPARING','READY','OUT_FOR_DELIVERY','COMPLETED','CANCELLED')),
    created_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX order_status_history_order ON order_status_history(order_id,created_at,id);
CREATE TABLE payments (
    order_id uuid PRIMARY KEY REFERENCES orders(id),
    method varchar(30) NOT NULL CHECK (method IN ('CASH_ON_DELIVERY','CASH_ON_PICKUP')),
    status varchar(20) NOT NULL CHECK (status IN ('PENDING','COLLECTED','CANCELLED')),
    amount numeric(16,2) NOT NULL CHECK (amount>=0),
    collected_at timestamptz,
    updated_at timestamptz NOT NULL DEFAULT now(),
    CHECK ((status='COLLECTED') = (collected_at IS NOT NULL))
);
