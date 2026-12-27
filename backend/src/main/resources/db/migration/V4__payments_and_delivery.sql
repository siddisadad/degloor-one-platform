ALTER TABLE orders
  ADD COLUMN delivery_mode varchar(24),
  ADD COLUMN delivery_fee decimal(10,2) NOT NULL DEFAULT 0,
  ADD COLUMN total decimal(16,2);
UPDATE orders SET delivery_mode=CASE WHEN fulfillment='PICKUP' THEN 'PICKUP' ELSE 'BUSINESS_DELIVERY' END;
ALTER TABLE orders MODIFY delivery_mode varchar(24) NOT NULL;
UPDATE orders SET total=subtotal+delivery_fee;

ALTER TABLE payments
  MODIFY method varchar(30) NOT NULL,
  MODIFY status varchar(20) NOT NULL;

CREATE TABLE payment_attempts (
  id char(36) PRIMARY KEY,
  order_id char(36) NOT NULL,
  provider varchar(20) NOT NULL,
  amount_minor bigint NOT NULL,
  currency char(3) NOT NULL,
  status varchar(20) NOT NULL,
  created_at datetime(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  updated_at datetime(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  FOREIGN KEY (order_id) REFERENCES orders(id),
  INDEX payment_attempts_order(order_id,created_at,id)
) ENGINE=InnoDB;

CREATE TABLE payment_transactions (
  event_id char(36) PRIMARY KEY,
  attempt_id char(36) NOT NULL,
  provider_reference char(36) NOT NULL UNIQUE,
  outcome varchar(20) NOT NULL,
  amount_minor bigint NOT NULL,
  currency char(3) NOT NULL,
  payload_hash char(64) NOT NULL,
  received_at datetime(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  UNIQUE(attempt_id),
  FOREIGN KEY (attempt_id) REFERENCES payment_attempts(id)
) ENGINE=InnoDB;

CREATE TABLE delivery_zones (
  id char(36) PRIMARY KEY,
  city_id char(36) NOT NULL,
  postal_code varchar(6) NOT NULL,
  name varchar(100) NOT NULL,
  fee decimal(10,2) NOT NULL,
  active boolean NOT NULL DEFAULT true,
  updated_at datetime(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  UNIQUE(city_id,postal_code),
  FOREIGN KEY (city_id) REFERENCES cities(id)
) ENGINE=InnoDB;

CREATE TABLE delivery_partners (
  user_id char(36) PRIMARY KEY,
  city_id char(36) NOT NULL,
  phone varchar(10) NOT NULL,
  vehicle varchar(100) NOT NULL,
  status varchar(20) NOT NULL,
  available boolean NOT NULL DEFAULT false,
  review_note varchar(500),
  updated_at datetime(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  FOREIGN KEY (user_id) REFERENCES users(id),
  FOREIGN KEY (city_id) REFERENCES cities(id)
) ENGINE=InnoDB;

CREATE TABLE deliveries (
  id char(36) PRIMARY KEY,
  order_id char(36) NOT NULL UNIQUE,
  zone_id char(36) NOT NULL,
  zone_name varchar(100) NOT NULL,
  status varchar(20) NOT NULL,
  partner_id char(36),
  created_at datetime(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  updated_at datetime(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  FOREIGN KEY (order_id) REFERENCES orders(id),
  FOREIGN KEY (zone_id) REFERENCES delivery_zones(id),
  FOREIGN KEY (partner_id) REFERENCES delivery_partners(user_id)
) ENGINE=InnoDB;
