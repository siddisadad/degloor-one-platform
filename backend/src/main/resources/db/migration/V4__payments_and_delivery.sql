-- Preserve cash orders and V3 business delivery/pickup.
ALTER TABLE orders ADD COLUMN delivery_mode varchar(24);
UPDATE orders SET delivery_mode=CASE WHEN fulfillment='PICKUP' THEN 'PICKUP' ELSE 'BUSINESS_DELIVERY' END;
ALTER TABLE orders ALTER COLUMN delivery_mode SET NOT NULL;
ALTER TABLE orders ADD CONSTRAINT orders_delivery_mode_check CHECK ((fulfillment='PICKUP' AND delivery_mode='PICKUP') OR (fulfillment='DELIVERY' AND delivery_mode IN ('BUSINESS_DELIVERY','PLATFORM_DELIVERY')));
ALTER TABLE orders ADD COLUMN delivery_fee numeric(10,2) NOT NULL DEFAULT 0 CHECK(delivery_fee>=0);
ALTER TABLE orders ADD COLUMN total numeric(16,2) GENERATED ALWAYS AS (subtotal+delivery_fee) STORED;
-- Named V3 auto-generated constraints; replace only the payment state checks.
ALTER TABLE payments DROP CONSTRAINT payments_method_check;
ALTER TABLE payments DROP CONSTRAINT payments_status_check;
ALTER TABLE payments DROP CONSTRAINT payments_check;
ALTER TABLE payments ADD CONSTRAINT payments_method_check CHECK(method IN ('CASH_ON_DELIVERY','CASH_ON_PICKUP','UPI_SANDBOX'));
ALTER TABLE payments ADD CONSTRAINT payments_status_check CHECK(status IN ('PENDING','COLLECTED','CANCELLED','SUCCESS','FAILED'));
ALTER TABLE payments ADD CONSTRAINT payments_method_state_check CHECK((method='UPI_SANDBOX' AND status IN ('PENDING','SUCCESS','FAILED','CANCELLED')) OR (method<>'UPI_SANDBOX' AND status IN ('PENDING','COLLECTED','CANCELLED')));
ALTER TABLE payments ADD CONSTRAINT payments_collection_check CHECK((status IN ('COLLECTED','SUCCESS'))=(collected_at IS NOT NULL));

CREATE TABLE payment_attempts(
    id uuid PRIMARY KEY,
    order_id uuid NOT NULL REFERENCES payments(order_id),
    provider varchar(20) NOT NULL CHECK(provider='LOCAL_SANDBOX'),
    amount_minor bigint NOT NULL CHECK(amount_minor>=0),
    currency char(3) NOT NULL CHECK(currency='INR'),
    status varchar(20) NOT NULL CHECK(status IN ('PENDING','SUCCESS','FAILED','CANCELLED')),
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX payment_attempts_order ON payment_attempts(order_id,created_at DESC,id);
CREATE UNIQUE INDEX payment_one_pending ON payment_attempts(order_id) WHERE status='PENDING';
CREATE UNIQUE INDEX payment_one_success ON payment_attempts(order_id) WHERE status='SUCCESS';
CREATE TABLE payment_transactions(
    event_id uuid PRIMARY KEY,
    attempt_id uuid NOT NULL REFERENCES payment_attempts(id),
    provider_reference uuid NOT NULL UNIQUE,
    outcome varchar(20) NOT NULL CHECK(outcome IN ('SUCCESS','FAILED')),
    amount_minor bigint NOT NULL CHECK(amount_minor>=0),
    currency char(3) NOT NULL CHECK(currency='INR'),
    payload_hash char(64) NOT NULL,
    received_at timestamptz NOT NULL DEFAULT now(),
    UNIQUE(attempt_id)
);

CREATE TABLE delivery_zones(
    id uuid PRIMARY KEY,
    city_id uuid NOT NULL REFERENCES cities(id),
    postal_code varchar(6) NOT NULL CHECK(postal_code ~ '^[1-9][0-9]{5}$'),
    name varchar(100) NOT NULL,
    fee numeric(10,2) NOT NULL CHECK(fee BETWEEN 0 AND 1000),
    active boolean NOT NULL DEFAULT true,
    updated_at timestamptz NOT NULL DEFAULT now(),
    UNIQUE(city_id,postal_code)
);
CREATE TABLE delivery_partners(
    user_id uuid PRIMARY KEY REFERENCES users(id),
    city_id uuid NOT NULL REFERENCES cities(id),
    phone varchar(10) NOT NULL CHECK(phone ~ '^[6-9][0-9]{9}$'),
    vehicle varchar(100) NOT NULL,
    status varchar(20) NOT NULL CHECK(status IN ('PENDING','APPROVED','REJECTED')),
    available boolean NOT NULL DEFAULT false,
    review_note varchar(500),
    updated_at timestamptz NOT NULL DEFAULT now(),
    CHECK(NOT available OR status='APPROVED')
);
CREATE TABLE deliveries(
    id uuid PRIMARY KEY,
    order_id uuid NOT NULL UNIQUE REFERENCES orders(id),
    zone_id uuid NOT NULL REFERENCES delivery_zones(id),
    zone_name varchar(100) NOT NULL,
    status varchar(20) NOT NULL CHECK(status IN ('CREATED','ASSIGNED','ACCEPTED','PICKED_UP','IN_TRANSIT','DELIVERED','CANCELLED')),
    partner_id uuid REFERENCES delivery_partners(user_id),
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    CHECK((status='CREATED' AND partner_id IS NULL) OR (status='CANCELLED') OR (status NOT IN ('CREATED','CANCELLED') AND partner_id IS NOT NULL))
);
CREATE INDEX deliveries_status ON deliveries(status,created_at DESC,id);
CREATE INDEX deliveries_partner ON deliveries(partner_id,updated_at DESC,id);
CREATE UNIQUE INDEX deliveries_one_active_partner ON deliveries(partner_id) WHERE status IN ('ASSIGNED','ACCEPTED','PICKED_UP','IN_TRANSIT');
CREATE TABLE delivery_status_history(
    id uuid PRIMARY KEY,
    delivery_id uuid NOT NULL REFERENCES deliveries(id),
    actor_id uuid NOT NULL REFERENCES users(id),
    event varchar(24) NOT NULL CHECK(event IN ('CREATED','ASSIGNED','ACCEPTED','DECLINED','PICKED_UP','IN_TRANSIT','DELIVERED','CANCELLED')),
    partner_id uuid REFERENCES delivery_partners(user_id),
    created_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX delivery_history ON delivery_status_history(delivery_id,created_at,id);
