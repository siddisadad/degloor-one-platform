ALTER TABLE products ADD COLUMN variant_group varchar(100) NOT NULL DEFAULT '';
ALTER TABLE products ADD CONSTRAINT products_group_requires_label
  CHECK(variant_group = '' OR variant_label <> '');

CREATE TABLE product_images (
  product_id char(36) PRIMARY KEY,
  media_type varchar(30) NOT NULL,
  content longblob NOT NULL,
  updated_at datetime(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  CONSTRAINT product_images_type_check CHECK(media_type IN ('image/jpeg','image/png')),
  CONSTRAINT product_images_size_check CHECK(octet_length(content) BETWEEN 1 AND 2097152),
  FOREIGN KEY (product_id) REFERENCES products(id) ON DELETE CASCADE
) ENGINE=InnoDB;

CREATE TABLE carts (
  user_id char(36) PRIMARY KEY,
  updated_at datetime(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
) ENGINE=InnoDB;

CREATE TABLE cart_items (
  id char(36) PRIMARY KEY,
  user_id char(36) NOT NULL,
  product_id char(36) NOT NULL,
  quantity integer NOT NULL,
  UNIQUE(user_id,product_id),
  CONSTRAINT cart_items_quantity_check CHECK(quantity BETWEEN 1 AND 99),
  FOREIGN KEY (user_id) REFERENCES carts(user_id) ON DELETE CASCADE,
  FOREIGN KEY (product_id) REFERENCES products(id)
) ENGINE=InnoDB;

CREATE TABLE orders (
  id char(36) PRIMARY KEY,
  customer_id char(36) NOT NULL,
  business_id char(36) NOT NULL,
  business_name varchar(150) NOT NULL,
  customer_name varchar(100) NOT NULL,
  fulfillment varchar(20) NOT NULL,
  address_snapshot json,
  subtotal decimal(16,2) NOT NULL,
  status varchar(30) NOT NULL,
  idempotency_key char(36) NOT NULL,
  request_fingerprint varchar(64) NOT NULL,
  created_at datetime(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  updated_at datetime(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  UNIQUE(customer_id,idempotency_key),
  CONSTRAINT orders_fulfillment_check CHECK(fulfillment IN ('DELIVERY','PICKUP')),
  CONSTRAINT orders_subtotal_check CHECK(subtotal>=0),
  CONSTRAINT orders_status_check CHECK(status IN ('PLACED','ACCEPTED','PREPARING','READY','OUT_FOR_DELIVERY','COMPLETED','CANCELLED')),
  CONSTRAINT orders_address_check CHECK((fulfillment='DELIVERY') = (address_snapshot IS NOT NULL)),
  FOREIGN KEY (customer_id) REFERENCES users(id),
  FOREIGN KEY (business_id) REFERENCES businesses(id),
  INDEX orders_customer(customer_id,created_at,id),
  INDEX orders_business(business_id,created_at,id)
) ENGINE=InnoDB;

CREATE TABLE order_items (
  id char(36) PRIMARY KEY,
  order_id char(36) NOT NULL,
  product_id char(36) NOT NULL,
  product_name varchar(150) NOT NULL,
  variant_label varchar(80) NOT NULL DEFAULT '',
  unit_price decimal(12,2) NOT NULL,
  quantity integer NOT NULL,
  reserved_stock boolean NOT NULL,
  UNIQUE(order_id,product_id),
  CONSTRAINT order_items_price_check CHECK(unit_price>=0),
  CONSTRAINT order_items_quantity_check CHECK(quantity BETWEEN 1 AND 99),
  FOREIGN KEY (order_id) REFERENCES orders(id),
  FOREIGN KEY (product_id) REFERENCES products(id),
  INDEX order_items_product(product_id)
) ENGINE=InnoDB;

CREATE TABLE order_status_history (
  id char(36) PRIMARY KEY,
  order_id char(36) NOT NULL,
  actor_id char(36) NOT NULL,
  status varchar(30) NOT NULL,
  created_at datetime(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  FOREIGN KEY (order_id) REFERENCES orders(id),
  FOREIGN KEY (actor_id) REFERENCES users(id),
  INDEX order_status_history_order(order_id,created_at,id)
) ENGINE=InnoDB;

CREATE TABLE payments (
  order_id char(36) PRIMARY KEY,
  method varchar(30) NOT NULL,
  status varchar(20) NOT NULL,
  amount decimal(16,2) NOT NULL,
  collected_at datetime(6),
  updated_at datetime(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  CONSTRAINT payments_method_check CHECK(method IN ('CASH_ON_DELIVERY','CASH_ON_PICKUP')),
  CONSTRAINT payments_status_check CHECK(status IN ('PENDING','COLLECTED','CANCELLED')),
  CONSTRAINT payments_amount_check CHECK(amount>=0),
  CONSTRAINT payments_collection_check CHECK((status='COLLECTED')=(collected_at IS NOT NULL)),
  FOREIGN KEY (order_id) REFERENCES orders(id)
) ENGINE=InnoDB;
