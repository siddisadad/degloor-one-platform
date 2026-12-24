-- Administrative controls; preserve existing account, business, review and complaint history.
ALTER TABLE businesses DROP CONSTRAINT businesses_status_check;
ALTER TABLE businesses ADD CONSTRAINT businesses_status_check CHECK(status IN ('PENDING','APPROVED','REJECTED','CHANGES_REQUESTED','SUSPENDED'));
ALTER TABLE review_moderation DROP CONSTRAINT review_moderation_decision_check;
ALTER TABLE review_moderation ADD CONSTRAINT review_moderation_decision_check CHECK(decision IN ('KEEP','HIDE','RESTORE'));
ALTER TABLE complaints ADD COLUMN priority varchar(12) NOT NULL DEFAULT 'NORMAL' CHECK(priority IN ('LOW','NORMAL','HIGH','URGENT'));
ALTER TABLE complaints ADD COLUMN assigned_admin_id uuid REFERENCES users(id);
CREATE INDEX complaints_assignment ON complaints(assigned_admin_id,status,priority,created_at);
CREATE INDEX audit_logs_created ON audit_logs(created_at DESC,id);
CREATE INDEX audit_logs_actor ON audit_logs(actor_id,created_at DESC,id);
CREATE INDEX audit_logs_entity ON audit_logs(entity_id,created_at DESC,id);
CREATE TABLE platform_settings(
    id integer PRIMARY KEY CHECK(id=1),
    public_notice varchar(300) NOT NULL DEFAULT '',
    support_sla_hours integer NOT NULL DEFAULT 48 CHECK(support_sla_hours BETWEEN 1 AND 720),
    revision bigint NOT NULL DEFAULT 0,
    updated_at timestamptz NOT NULL DEFAULT now()
);
INSERT INTO platform_settings(id) VALUES(1);
