CREATE TABLE service_categories (
  id char(36) PRIMARY KEY,
  name varchar(80) NOT NULL,
  description varchar(300) NOT NULL DEFAULT '',
  active boolean NOT NULL DEFAULT true,
  updated_at datetime(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  UNIQUE(name)
) ENGINE=InnoDB;
INSERT INTO service_categories(id,name,description) VALUES
('50000000-0000-4000-8000-000000000001','Electrical','Electrical repairs and installation'),
('50000000-0000-4000-8000-000000000002','Plumbing','Plumbing repairs and installation'),
('50000000-0000-4000-8000-000000000003','Appliance repair','Household appliance servicing'),
('50000000-0000-4000-8000-000000000004','Cleaning','Residential cleaning services'),
('50000000-0000-4000-8000-000000000005','Home maintenance','General maintenance and repair'),
('50000000-0000-4000-8000-000000000006','Tutoring','Local in-person tutoring');

CREATE TABLE service_providers (
  id char(36) PRIMARY KEY,
  user_id char(36) NOT NULL UNIQUE,
  city_id char(36) NOT NULL,
  name varchar(100) NOT NULL,
  area varchar(100) NOT NULL,
  phone varchar(10) NOT NULL,
  description varchar(1000) NOT NULL,
  status varchar(20) NOT NULL,
  available boolean NOT NULL DEFAULT false,
  review_note varchar(500),
  created_at datetime(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  updated_at datetime(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  FOREIGN KEY (user_id) REFERENCES users(id),
  FOREIGN KEY (city_id) REFERENCES cities(id),
  INDEX service_providers_discovery(city_id,status,available)
) ENGINE=InnoDB;

CREATE TABLE service_provider_categories (
  provider_id char(36) NOT NULL,
  category_id char(36) NOT NULL,
  PRIMARY KEY(provider_id,category_id),
  FOREIGN KEY (provider_id) REFERENCES service_providers(id) ON DELETE CASCADE,
  FOREIGN KEY (category_id) REFERENCES service_categories(id)
) ENGINE=InnoDB;

CREATE TABLE service_requests (
  id char(36) PRIMARY KEY,
  customer_id char(36) NOT NULL,
  provider_id char(36) NOT NULL,
  category_id char(36) NOT NULL,
  category_name varchar(80) NOT NULL,
  provider_name varchar(100) NOT NULL,
  customer_name varchar(100) NOT NULL,
  address_snapshot json NOT NULL,
  details varchar(1000) NOT NULL,
  scheduled_start datetime(6) NOT NULL,
  scheduled_end datetime(6) NOT NULL,
  status varchar(32) NOT NULL,
  idempotency_key char(36) NOT NULL,
  request_fingerprint char(64) NOT NULL,
  created_at datetime(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  updated_at datetime(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  UNIQUE(customer_id,idempotency_key),
  FOREIGN KEY (customer_id) REFERENCES users(id),
  FOREIGN KEY (provider_id) REFERENCES service_providers(id),
  FOREIGN KEY (category_id) REFERENCES service_categories(id)
) ENGINE=InnoDB;

CREATE TABLE reviews (
  id char(36) PRIMARY KEY,
  customer_id char(36) NOT NULL,
  order_id char(36) UNIQUE,
  service_request_id char(36) UNIQUE,
  business_id char(36),
  provider_id char(36),
  rating smallint NOT NULL,
  comment varchar(1000) NOT NULL DEFAULT '',
  status varchar(20) NOT NULL DEFAULT 'PUBLISHED',
  created_at datetime(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  FOREIGN KEY (customer_id) REFERENCES users(id),
  FOREIGN KEY (order_id) REFERENCES orders(id),
  FOREIGN KEY (service_request_id) REFERENCES service_requests(id),
  FOREIGN KEY (business_id) REFERENCES businesses(id),
  FOREIGN KEY (provider_id) REFERENCES service_providers(id)
) ENGINE=InnoDB;

CREATE TABLE review_reports (
  id char(36) PRIMARY KEY,
  review_id char(36) NOT NULL,
  reporter_id char(36) NOT NULL,
  reason varchar(500) NOT NULL,
  created_at datetime(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  resolved_at datetime(6),
  UNIQUE(review_id,reporter_id),
  FOREIGN KEY (review_id) REFERENCES reviews(id),
  FOREIGN KEY (reporter_id) REFERENCES users(id)
) ENGINE=InnoDB;

CREATE TABLE review_moderation (
  id char(36) PRIMARY KEY,
  review_id char(36) NOT NULL,
  actor_id char(36) NOT NULL,
  decision varchar(10) NOT NULL,
  note varchar(1000) NOT NULL,
  created_at datetime(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  FOREIGN KEY (review_id) REFERENCES reviews(id),
  FOREIGN KEY (actor_id) REFERENCES users(id)
) ENGINE=InnoDB;

CREATE TABLE notification_preferences (
  user_id char(36) PRIMARY KEY,
  in_app_enabled boolean NOT NULL DEFAULT true,
  FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
) ENGINE=InnoDB;

CREATE TABLE notifications (
  id char(36) PRIMARY KEY,
  user_id char(36) NOT NULL,
  event_key varchar(160) NOT NULL,
  event_type varchar(60) NOT NULL,
  title varchar(120) NOT NULL,
  message varchar(300) NOT NULL,
  entity_type varchar(40) NOT NULL,
  entity_id char(36) NOT NULL,
  created_at datetime(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  read_at datetime(6),
  UNIQUE(user_id,event_key),
  FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
) ENGINE=InnoDB;

CREATE TABLE complaints (
  id char(36) PRIMARY KEY,
  reporter_id char(36) NOT NULL,
  order_id char(36),
  service_request_id char(36),
  subject varchar(120) NOT NULL,
  description varchar(2000) NOT NULL,
  status varchar(20) NOT NULL,
  idempotency_key char(36) NOT NULL,
  request_fingerprint char(64) NOT NULL,
  created_at datetime(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  updated_at datetime(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  UNIQUE(reporter_id,idempotency_key),
  FOREIGN KEY (reporter_id) REFERENCES users(id),
  FOREIGN KEY (order_id) REFERENCES orders(id),
  FOREIGN KEY (service_request_id) REFERENCES service_requests(id)
) ENGINE=InnoDB;

CREATE TABLE complaint_history (
  id char(36) PRIMARY KEY,
  complaint_id char(36) NOT NULL,
  actor_id char(36) NOT NULL,
  status varchar(20) NOT NULL,
  response varchar(1000) NOT NULL DEFAULT '',
  created_at datetime(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  FOREIGN KEY (complaint_id) REFERENCES complaints(id),
  FOREIGN KEY (actor_id) REFERENCES users(id)
) ENGINE=InnoDB;
