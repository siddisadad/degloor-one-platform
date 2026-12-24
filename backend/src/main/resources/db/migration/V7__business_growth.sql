-- Historical orders keep their original totals; only the derived total expression changes.
CREATE TABLE offers (
    id uuid PRIMARY KEY, business_id uuid NOT NULL REFERENCES businesses(id),
    title varchar(120) NOT NULL, description varchar(500) NOT NULL DEFAULT '',
    discount_type varchar(20) NOT NULL CHECK(discount_type IN ('PERCENT','FIXED')),
    discount_value numeric(12,2) NOT NULL CHECK(discount_value>0),
    minimum_subtotal numeric(16,2) NOT NULL CHECK(minimum_subtotal>=0),
    starts_at timestamptz NOT NULL, ends_at timestamptz NOT NULL CHECK(ends_at>starts_at),
    status varchar(16) NOT NULL DEFAULT 'ACTIVE' CHECK(status IN ('ACTIVE','PAUSED','REMOVED')),
    created_at timestamptz NOT NULL DEFAULT now(), updated_at timestamptz NOT NULL DEFAULT now(),
    CHECK((discount_type='PERCENT' AND discount_value<=90) OR (discount_type='FIXED' AND discount_value<minimum_subtotal))
);
CREATE INDEX offers_business_active ON offers(business_id,starts_at,ends_at) WHERE status='ACTIVE';
CREATE INDEX offers_admin_queue ON offers(status,created_at DESC);
ALTER TABLE orders ADD COLUMN offer_id uuid REFERENCES offers(id);
ALTER TABLE orders ADD COLUMN offer_title varchar(120);
ALTER TABLE orders ADD COLUMN discount_amount numeric(16,2) NOT NULL DEFAULT 0 CHECK(discount_amount>=0 AND discount_amount<=subtotal);
ALTER TABLE orders ADD CONSTRAINT order_discount_snapshot CHECK((offer_id IS NULL AND offer_title IS NULL AND discount_amount=0) OR (offer_id IS NOT NULL AND offer_title IS NOT NULL AND discount_amount>0));
ALTER TABLE orders DROP COLUMN total;
ALTER TABLE orders ADD COLUMN total numeric(16,2) GENERATED ALWAYS AS (subtotal-discount_amount+delivery_fee) STORED;
CREATE INDEX orders_reporting ON orders(created_at,business_id,status);
CREATE INDEX orders_offer ON orders(offer_id) WHERE offer_id IS NOT NULL;

-- Explicitly labelled, scheduled placement; no automatic ranking or advertising billing.
CREATE TABLE featured_placements (
    id uuid PRIMARY KEY, business_id uuid NOT NULL REFERENCES businesses(id), product_id uuid REFERENCES products(id),
    starts_at timestamptz NOT NULL, ends_at timestamptz NOT NULL CHECK(ends_at>starts_at),
    active boolean NOT NULL DEFAULT true, updated_at timestamptz NOT NULL DEFAULT now(),
    UNIQUE NULLS NOT DISTINCT (business_id,product_id)
);
CREATE INDEX featured_active ON featured_placements(starts_at,ends_at) WHERE active;

-- Catalogue metadata and manual assignment only, not billing or paid entitlement enforcement.
CREATE TABLE subscription_plans (
    code varchar(30) PRIMARY KEY, name varchar(80) NOT NULL, description varchar(500) NOT NULL,
    monthly_price numeric(12,2) CHECK(monthly_price>=0), active boolean NOT NULL DEFAULT true,
    updated_at timestamptz NOT NULL DEFAULT now()
);
INSERT INTO subscription_plans(code,name,description,monthly_price) VALUES
    ('FREE','Free','Core business listing and catalogue.',0),
    ('GROWTH','Growth','Proposed enhanced business tools. Pricing not set.',NULL),
    ('PRO','Pro','Proposed advanced business tools. Pricing not set.',NULL);
CREATE TABLE business_subscriptions (
    business_id uuid PRIMARY KEY REFERENCES businesses(id), plan_code varchar(30) NOT NULL REFERENCES subscription_plans(code),
    plan_name varchar(80) NOT NULL, monthly_price numeric(12,2) CHECK(monthly_price>=0),
    starts_on date NOT NULL, ends_on date NOT NULL CHECK(ends_on>=starts_on),
    updated_at timestamptz NOT NULL DEFAULT now()
);
