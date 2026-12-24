-- Additive community/service module. Existing marketplace, payment and delivery rows are untouched.
CREATE TABLE service_categories(
    id uuid PRIMARY KEY,
    name varchar(80) NOT NULL,
    description varchar(300) NOT NULL DEFAULT '',
    active boolean NOT NULL DEFAULT true,
    updated_at timestamptz NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX service_category_name ON service_categories(lower(name));
INSERT INTO service_categories(id,name,description) VALUES
('50000000-0000-4000-8000-000000000001','Electrical','Electrical repairs and installation'),
('50000000-0000-4000-8000-000000000002','Plumbing','Plumbing repairs and installation'),
('50000000-0000-4000-8000-000000000003','Appliance repair','Household appliance servicing'),
('50000000-0000-4000-8000-000000000004','Cleaning','Residential cleaning services'),
('50000000-0000-4000-8000-000000000005','Home maintenance','General maintenance and repair'),
('50000000-0000-4000-8000-000000000006','Tutoring','Local in-person tutoring');
CREATE TABLE service_providers(
    id uuid PRIMARY KEY,
    user_id uuid NOT NULL UNIQUE REFERENCES users(id),
    city_id uuid NOT NULL REFERENCES cities(id),
    name varchar(100) NOT NULL,
    area varchar(100) NOT NULL,
    phone varchar(10) NOT NULL CHECK(phone ~ '^[6-9][0-9]{9}$'),
    description varchar(1000) NOT NULL,
    status varchar(20) NOT NULL CHECK(status IN ('PENDING','APPROVED','REJECTED')),
    available boolean NOT NULL DEFAULT false,
    review_note varchar(500),
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    CHECK(NOT available OR status='APPROVED')
);
CREATE INDEX service_providers_discovery ON service_providers(city_id,status,available);
CREATE TABLE service_provider_categories(
    provider_id uuid NOT NULL REFERENCES service_providers(id) ON DELETE CASCADE,
    category_id uuid NOT NULL REFERENCES service_categories(id),
    PRIMARY KEY(provider_id,category_id)
);
CREATE INDEX service_provider_category_search ON service_provider_categories(category_id,provider_id);
CREATE TABLE service_requests(
    id uuid PRIMARY KEY,
    customer_id uuid NOT NULL REFERENCES users(id),
    provider_id uuid NOT NULL REFERENCES service_providers(id),
    category_id uuid NOT NULL REFERENCES service_categories(id),
    category_name varchar(80) NOT NULL,
    provider_name varchar(100) NOT NULL,
    customer_name varchar(100) NOT NULL,
    address_snapshot jsonb NOT NULL,
    details varchar(1000) NOT NULL,
    scheduled_start timestamptz NOT NULL,
    scheduled_end timestamptz NOT NULL,
    status varchar(32) NOT NULL CHECK(status IN ('REQUESTED','ACCEPTED','IN_PROGRESS','AWAITING_CONFIRMATION','COMPLETED','DECLINED','CANCELLED')),
    idempotency_key uuid NOT NULL,
    request_fingerprint char(64) NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    UNIQUE(customer_id,idempotency_key),
    CHECK(scheduled_end>scheduled_start AND scheduled_end<=scheduled_start+interval '4 hours')
);
CREATE INDEX service_requests_customer ON service_requests(customer_id,created_at DESC,id);
CREATE INDEX service_requests_provider ON service_requests(provider_id,created_at DESC,id);
CREATE INDEX service_requests_schedule ON service_requests(provider_id,scheduled_start,scheduled_end) WHERE status IN ('ACCEPTED','IN_PROGRESS','AWAITING_CONFIRMATION');
CREATE TABLE service_request_history(
    id uuid PRIMARY KEY,
    request_id uuid NOT NULL REFERENCES service_requests(id),
    actor_id uuid NOT NULL REFERENCES users(id),
    status varchar(32) NOT NULL CHECK(status IN ('REQUESTED','ACCEPTED','IN_PROGRESS','AWAITING_CONFIRMATION','COMPLETED','DECLINED','CANCELLED')),
    created_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX service_request_history_request ON service_request_history(request_id,created_at,id);

CREATE TABLE reviews(
    id uuid PRIMARY KEY,
    customer_id uuid NOT NULL REFERENCES users(id),
    order_id uuid UNIQUE REFERENCES orders(id),
    service_request_id uuid UNIQUE REFERENCES service_requests(id),
    business_id uuid REFERENCES businesses(id),
    provider_id uuid REFERENCES service_providers(id),
    rating smallint NOT NULL CHECK(rating BETWEEN 1 AND 5),
    comment varchar(1000) NOT NULL DEFAULT '',
    status varchar(20) NOT NULL DEFAULT 'PUBLISHED' CHECK(status IN ('PUBLISHED','HIDDEN')),
    created_at timestamptz NOT NULL DEFAULT now(),
    CHECK((order_id IS NOT NULL AND business_id IS NOT NULL AND service_request_id IS NULL AND provider_id IS NULL) OR (service_request_id IS NOT NULL AND provider_id IS NOT NULL AND order_id IS NULL AND business_id IS NULL))
);
CREATE INDEX reviews_business_published ON reviews(business_id,created_at DESC,id) WHERE status='PUBLISHED';
CREATE INDEX reviews_provider_published ON reviews(provider_id,created_at DESC,id) WHERE status='PUBLISHED';
CREATE TABLE review_reports(
    id uuid PRIMARY KEY,
    review_id uuid NOT NULL REFERENCES reviews(id),
    reporter_id uuid NOT NULL REFERENCES users(id),
    reason varchar(500) NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    resolved_at timestamptz,
    UNIQUE(review_id,reporter_id)
);
CREATE INDEX review_reports_open ON review_reports(review_id) WHERE resolved_at IS NULL;
CREATE TABLE review_moderation(
    id uuid PRIMARY KEY,
    review_id uuid NOT NULL REFERENCES reviews(id),
    actor_id uuid NOT NULL REFERENCES users(id),
    decision varchar(10) NOT NULL CHECK(decision IN ('KEEP','HIDE')),
    note varchar(500) NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE notification_preferences(
    user_id uuid PRIMARY KEY REFERENCES users(id) ON DELETE CASCADE,
    in_app_enabled boolean NOT NULL DEFAULT true
);
CREATE TABLE notifications(
    id uuid PRIMARY KEY,
    user_id uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    event_key varchar(160) NOT NULL,
    event_type varchar(60) NOT NULL,
    title varchar(120) NOT NULL,
    message varchar(300) NOT NULL,
    entity_type varchar(40) NOT NULL,
    entity_id uuid NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    read_at timestamptz,
    UNIQUE(user_id,event_key)
);
CREATE INDEX notifications_user ON notifications(user_id,created_at DESC,id);
CREATE INDEX notifications_unread ON notifications(user_id) WHERE read_at IS NULL;

CREATE TABLE complaints(
    id uuid PRIMARY KEY,
    reporter_id uuid NOT NULL REFERENCES users(id),
    order_id uuid REFERENCES orders(id),
    service_request_id uuid REFERENCES service_requests(id),
    subject varchar(120) NOT NULL,
    description varchar(2000) NOT NULL,
    status varchar(20) NOT NULL CHECK(status IN ('OPEN','IN_REVIEW','RESOLVED')),
    idempotency_key uuid NOT NULL,
    request_fingerprint char(64) NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    UNIQUE(reporter_id,idempotency_key),
    CHECK(order_id IS NULL OR service_request_id IS NULL)
);
CREATE INDEX complaints_reporter ON complaints(reporter_id,created_at DESC,id);
CREATE INDEX complaints_status ON complaints(status,created_at DESC,id);
CREATE TABLE complaint_history(
    id uuid PRIMARY KEY,
    complaint_id uuid NOT NULL REFERENCES complaints(id),
    actor_id uuid NOT NULL REFERENCES users(id),
    status varchar(20) NOT NULL CHECK(status IN ('OPEN','IN_REVIEW','RESOLVED')),
    response varchar(1000) NOT NULL DEFAULT '',
    created_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX complaint_history_complaint ON complaint_history(complaint_id,created_at,id);
