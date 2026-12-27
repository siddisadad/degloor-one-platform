-- Restore omitted constraints and history tables from the MySQL conversion.
-- Fail on invalid legacy rows; do not delete or silently rewrite workflow history.
ALTER TABLE payments DROP CHECK payments_method_check, DROP CHECK payments_status_check, DROP CHECK payments_collection_check,
  ADD CONSTRAINT payments_method_check CHECK (method IN ('CASH_ON_DELIVERY','CASH_ON_PICKUP','UPI_SANDBOX')),
  ADD CONSTRAINT payments_status_check CHECK (status IN ('PENDING','COLLECTED','CANCELLED','SUCCESS','FAILED')),
  ADD CONSTRAINT payments_method_state_check CHECK ((method='UPI_SANDBOX' AND status IN ('PENDING','SUCCESS','FAILED','CANCELLED')) OR (method<>'UPI_SANDBOX' AND status IN ('PENDING','COLLECTED','CANCELLED'))),
  ADD CONSTRAINT payments_collection_check CHECK ((status IN ('COLLECTED','SUCCESS'))=(collected_at IS NOT NULL));
ALTER TABLE businesses DROP CHECK businesses_status_check,
  ADD CONSTRAINT businesses_status_check CHECK (status IN ('PENDING','APPROVED','REJECTED','CHANGES_REQUESTED','SUSPENDED'));
ALTER TABLE orders
  ADD CONSTRAINT orders_delivery_mode_check CHECK ((fulfillment='PICKUP' AND delivery_mode='PICKUP') OR (fulfillment='DELIVERY' AND delivery_mode IN ('BUSINESS_DELIVERY','PLATFORM_DELIVERY'))),
  ADD CONSTRAINT orders_fee_check CHECK (delivery_fee>=0),
  ADD CONSTRAINT orders_discount_check CHECK (discount_amount BETWEEN 0 AND subtotal);
ALTER TABLE products ADD UNIQUE INDEX products_unique_sku (business_id,(LOWER(sku)));
ALTER TABLE payment_attempts
  ADD CONSTRAINT payment_attempt_valid CHECK (provider='LOCAL_SANDBOX' AND amount_minor>=0 AND currency='INR' AND status IN ('PENDING','SUCCESS','FAILED','CANCELLED')),
  ADD UNIQUE INDEX payment_one_pending ((CASE WHEN status='PENDING' THEN order_id ELSE NULL END)),
  ADD UNIQUE INDEX payment_one_success ((CASE WHEN status='SUCCESS' THEN order_id ELSE NULL END));
ALTER TABLE payment_transactions
  ADD CONSTRAINT payment_transaction_valid CHECK (outcome IN ('SUCCESS','FAILED') AND amount_minor>=0 AND currency='INR');
ALTER TABLE delivery_partners ADD CONSTRAINT delivery_partner_valid CHECK (phone REGEXP '^[6-9][0-9]{9}$' AND status IN ('PENDING','APPROVED','REJECTED') AND (NOT available OR status='APPROVED'));
ALTER TABLE deliveries
  ADD CONSTRAINT delivery_state_valid CHECK (status IN ('CREATED','ASSIGNED','ACCEPTED','PICKED_UP','IN_TRANSIT','DELIVERED','CANCELLED') AND ((status='CREATED' AND partner_id IS NULL) OR status='CANCELLED' OR (status NOT IN ('CREATED','CANCELLED') AND partner_id IS NOT NULL))),
  ADD UNIQUE INDEX delivery_one_active_partner ((CASE WHEN status IN ('ASSIGNED','ACCEPTED','PICKED_UP','IN_TRANSIT') THEN partner_id ELSE NULL END));
CREATE TABLE delivery_status_history (
  id CHAR(36) PRIMARY KEY,
  delivery_id CHAR(36) NOT NULL,
  actor_id CHAR(36) NOT NULL,
  event VARCHAR(24) NOT NULL CHECK (event IN ('CREATED','ASSIGNED','ACCEPTED','DECLINED','PICKED_UP','IN_TRANSIT','DELIVERED','CANCELLED')),
  partner_id CHAR(36),
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  FOREIGN KEY (delivery_id) REFERENCES deliveries(id),
  FOREIGN KEY (actor_id) REFERENCES users(id),
  FOREIGN KEY (partner_id) REFERENCES delivery_partners(user_id),
  INDEX delivery_history(delivery_id,created_at,id)
) ENGINE=InnoDB;
CREATE TABLE service_request_history (
  id CHAR(36) PRIMARY KEY,
  request_id CHAR(36) NOT NULL,
  actor_id CHAR(36) NOT NULL,
  status VARCHAR(32) NOT NULL CHECK (status IN ('REQUESTED','ACCEPTED','IN_PROGRESS','AWAITING_CONFIRMATION','COMPLETED','DECLINED','CANCELLED')),
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  FOREIGN KEY (request_id) REFERENCES service_requests(id),
  FOREIGN KEY (actor_id) REFERENCES users(id),
  INDEX service_request_history_request(request_id,created_at,id)
) ENGINE=InnoDB;
ALTER TABLE service_providers ADD CONSTRAINT service_provider_valid CHECK (phone REGEXP '^[6-9][0-9]{9}$' AND status IN ('PENDING','APPROVED','REJECTED') AND (NOT available OR status='APPROVED'));
ALTER TABLE service_requests
  ADD CONSTRAINT service_request_valid CHECK (status IN ('REQUESTED','ACCEPTED','IN_PROGRESS','AWAITING_CONFIRMATION','COMPLETED','DECLINED','CANCELLED') AND scheduled_end>scheduled_start AND scheduled_end<=DATE_ADD(scheduled_start,INTERVAL 4 HOUR)),
  ADD INDEX service_requests_schedule(provider_id,status,scheduled_start,scheduled_end);
ALTER TABLE reviews ADD CONSTRAINT review_valid CHECK (rating BETWEEN 1 AND 5 AND status IN ('PUBLISHED','HIDDEN') AND ((order_id IS NOT NULL AND business_id IS NOT NULL AND service_request_id IS NULL AND provider_id IS NULL) OR (service_request_id IS NOT NULL AND provider_id IS NOT NULL AND order_id IS NULL AND business_id IS NULL)));
ALTER TABLE review_moderation ADD CONSTRAINT moderation_decision_valid CHECK (decision IN ('KEEP','HIDE','RESTORE'));
ALTER TABLE complaints ADD CONSTRAINT complaint_valid CHECK (status IN ('OPEN','IN_REVIEW','RESOLVED') AND priority IN ('LOW','NORMAL','HIGH','URGENT') AND (order_id IS NULL OR service_request_id IS NULL));
ALTER TABLE platform_settings ADD CONSTRAINT platform_settings_valid CHECK (id=1 AND support_sla_hours BETWEEN 1 AND 720);
ALTER TABLE products ADD UNIQUE INDEX products_unique_variant ((CASE WHEN variant_group<>'' THEN business_id ELSE NULL END), (LOWER(variant_group)), (LOWER(variant_label)));
ALTER TABLE employer_profiles ADD CONSTRAINT employer_status_valid CHECK (status IN ('PENDING','APPROVED','REJECTED'));
ALTER TABLE job_seeker_profiles ADD CONSTRAINT seeker_experience_valid CHECK (experience_years BETWEEN 0 AND 60);
ALTER TABLE jobs
  ADD CONSTRAINT job_state_valid CHECK (employment_type IN ('FULL_TIME','PART_TIME','CONTRACT','INTERNSHIP') AND vacancies BETWEEN 1 AND 100 AND status IN ('DRAFT','PENDING','PUBLISHED','REJECTED','CLOSED','REMOVED')),
  ADD CONSTRAINT job_salary_valid CHECK ((salary_min IS NULL AND salary_max IS NULL) OR (salary_min IS NOT NULL AND salary_max IS NOT NULL AND salary_min>=0 AND salary_max>=salary_min));
ALTER TABLE job_applications ADD CONSTRAINT application_status_valid CHECK (status IN ('APPLIED','SHORTLISTED','INTERVIEW','HIRED','REJECTED','WITHDRAWN'));
ALTER TABLE job_application_history ADD CONSTRAINT application_history_status_valid CHECK (status IN ('APPLIED','SHORTLISTED','INTERVIEW','HIRED','REJECTED','WITHDRAWN'));
