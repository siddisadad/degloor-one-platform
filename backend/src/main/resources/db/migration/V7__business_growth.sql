CREATE TABLE offers (
  id char(36) PRIMARY KEY,
  business_id char(36) NOT NULL,
  title varchar(120) NOT NULL,
  description varchar(500) NOT NULL DEFAULT '',
  discount_type varchar(20) NOT NULL,
  discount_value decimal(12,2) NOT NULL,
  minimum_subtotal decimal(16,2) NOT NULL,
  starts_at datetime(6) NOT NULL,
  ends_at datetime(6) NOT NULL,
  status varchar(16) NOT NULL DEFAULT 'ACTIVE',
  created_at datetime(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  updated_at datetime(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  FOREIGN KEY (business_id) REFERENCES businesses(id)
) ENGINE=InnoDB;

ALTER TABLE orders
  ADD COLUMN offer_id char(36),
  ADD COLUMN offer_title varchar(120),
  ADD COLUMN discount_amount decimal(16,2) NOT NULL DEFAULT 0,
  ADD FOREIGN KEY (offer_id) REFERENCES offers(id);

CREATE TABLE featured_placements (
  id char(36) PRIMARY KEY,
  business_id char(36) NOT NULL,
  product_id char(36),
  starts_at datetime(6) NOT NULL,
  ends_at datetime(6) NOT NULL,
  active boolean NOT NULL DEFAULT true,
  updated_at datetime(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  UNIQUE(business_id,product_id),
  FOREIGN KEY (business_id) REFERENCES businesses(id),
  FOREIGN KEY (product_id) REFERENCES products(id)
) ENGINE=InnoDB;

CREATE TABLE subscription_plans (
  code varchar(30) PRIMARY KEY,
  name varchar(80) NOT NULL,
  description varchar(500) NOT NULL,
  monthly_price decimal(12,2),
  active boolean NOT NULL DEFAULT true,
  updated_at datetime(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6)
) ENGINE=InnoDB;
INSERT INTO subscription_plans(code,name,description,monthly_price) VALUES
('FREE','Free','Core business listing and catalogue.',0),
('GROWTH','Growth','Proposed enhanced business tools.',NULL),
('PRO','PRO','Proposed advanced business tools.',NULL);

CREATE TABLE business_subscriptions (
  business_id char(36) PRIMARY KEY,
  plan_code varchar(30) NOT NULL,
  plan_name varchar(80) NOT NULL,
  monthly_price decimal(12,2),
  starts_on date NOT NULL,
  ends_on date NOT NULL,
  updated_at datetime(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  FOREIGN KEY (business_id) REFERENCES businesses(id),
  FOREIGN KEY (plan_code) REFERENCES subscription_plans(code)
) ENGINE=InnoDB;
