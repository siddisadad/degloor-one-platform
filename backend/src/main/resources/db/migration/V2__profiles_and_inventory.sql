CREATE TABLE addresses (
  id char(36) PRIMARY KEY,
  user_id char(36) NOT NULL,
  city_id char(36) NOT NULL,
  label varchar(50) NOT NULL,
  recipient_name varchar(100) NOT NULL,
  phone varchar(10) NOT NULL,
  line1 varchar(250) NOT NULL,
  line2 varchar(250) NOT NULL DEFAULT '',
  area varchar(100) NOT NULL,
  postal_code varchar(6) NOT NULL,
  is_default boolean NOT NULL DEFAULT false,
  created_at datetime(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  updated_at datetime(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  CONSTRAINT addresses_phone_check CHECK(phone REGEXP '^[6-9][0-9]{9}$'),
  CONSTRAINT addresses_postal_check CHECK(postal_code REGEXP '^[1-9][0-9]{5}$'),
  FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
  FOREIGN KEY (city_id) REFERENCES cities(id),
  INDEX addresses_user_id(user_id)
) ENGINE=InnoDB;

ALTER TABLE businesses
  ADD COLUMN public_phone varchar(10),
  ADD COLUMN opening_hours varchar(200) NOT NULL DEFAULT '';
ALTER TABLE businesses ADD CONSTRAINT businesses_phone_check
  CHECK(public_phone IS NULL OR public_phone REGEXP '^[6-9][0-9]{9}$');

ALTER TABLE products
  ADD COLUMN sku varchar(60),
  ADD COLUMN variant_label varchar(80) NOT NULL DEFAULT '',
  ADD COLUMN stock_quantity integer;
ALTER TABLE products ADD CONSTRAINT products_quantity_check
  CHECK(stock_quantity IS NULL OR stock_quantity BETWEEN 0 AND 1000000);
ALTER TABLE products ADD CONSTRAINT products_quantity_matches_availability
  CHECK(stock_quantity IS NULL OR in_stock = (stock_quantity > 0));
