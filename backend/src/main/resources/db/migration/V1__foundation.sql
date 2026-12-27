CREATE TABLE cities (
  id char(36) PRIMARY KEY,
  name varchar(100) NOT NULL,
  state varchar(100) NOT NULL,
  country varchar(100) NOT NULL,
  UNIQUE(name,state,country)
) ENGINE=InnoDB;
INSERT INTO cities VALUES ('10000000-0000-4000-8000-000000000001','Degloor','Maharashtra','India');

CREATE TABLE users (
  id char(36) PRIMARY KEY,
  email varchar(254) NOT NULL UNIQUE,
  display_name varchar(100) NOT NULL,
  password_hash varchar(100) NOT NULL,
  active boolean NOT NULL DEFAULT true,
  created_at datetime(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  updated_at datetime(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6)
) ENGINE=InnoDB;

CREATE TABLE roles (name varchar(40) PRIMARY KEY) ENGINE=InnoDB;
INSERT INTO roles VALUES
('CUSTOMER'),('BUSINESS_OWNER'),('BUSINESS_STAFF'),('SERVICE_PROVIDER'),
('DELIVERY_PARTNER'),('JOB_SEEKER'),('EMPLOYER'),('ADMIN'),('SUPER_ADMIN');

CREATE TABLE user_roles (
  user_id char(36) NOT NULL,
  role_name varchar(40) NOT NULL,
  PRIMARY KEY(user_id,role_name),
  FOREIGN KEY (user_id) REFERENCES users(id),
  FOREIGN KEY (role_name) REFERENCES roles(name)
) ENGINE=InnoDB;

CREATE TABLE sessions (
  id char(36) PRIMARY KEY,
  user_id char(36) NOT NULL,
  access_hash char(64) NOT NULL UNIQUE,
  refresh_hash char(64) NOT NULL UNIQUE,
  access_expires_at datetime(6) NOT NULL,
  refresh_expires_at datetime(6) NOT NULL,
  created_at datetime(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  FOREIGN KEY (user_id) REFERENCES users(id),
  INDEX sessions_user_id(user_id)
) ENGINE=InnoDB;

CREATE TABLE businesses (
  id char(36) PRIMARY KEY,
  owner_id char(36) NOT NULL,
  city_id char(36) NOT NULL,
  name varchar(150) NOT NULL,
  category varchar(80) NOT NULL,
  area varchar(100) NOT NULL,
  address varchar(250) NOT NULL,
  description varchar(1000) NOT NULL DEFAULT '',
  status varchar(20) NOT NULL DEFAULT 'PENDING',
  review_note varchar(500),
  created_at datetime(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  updated_at datetime(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  CONSTRAINT businesses_status_check CHECK(status IN ('PENDING','APPROVED','REJECTED','CHANGES_REQUESTED')),
  FOREIGN KEY (owner_id) REFERENCES users(id),
  FOREIGN KEY (city_id) REFERENCES cities(id),
  INDEX businesses_discovery(city_id,status,category),
  INDEX businesses_owner(owner_id)
) ENGINE=InnoDB;

CREATE TABLE products (
  id char(36) PRIMARY KEY,
  business_id char(36) NOT NULL,
  name varchar(150) NOT NULL,
  category varchar(80) NOT NULL,
  description varchar(1000) NOT NULL DEFAULT '',
  price decimal(12,2) NOT NULL,
  in_stock boolean NOT NULL DEFAULT true,
  published boolean NOT NULL DEFAULT false,
  created_at datetime(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  updated_at datetime(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  CONSTRAINT products_price_check CHECK(price>=0),
  FOREIGN KEY (business_id) REFERENCES businesses(id),
  INDEX products_catalog(business_id,published)
) ENGINE=InnoDB;

CREATE TABLE audit_logs (
  id char(36) PRIMARY KEY,
  actor_id char(36) NOT NULL,
  action varchar(80) NOT NULL,
  entity_id char(36) NOT NULL,
  details varchar(500) NOT NULL,
  created_at datetime(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  FOREIGN KEY (actor_id) REFERENCES users(id)
) ENGINE=InnoDB;
