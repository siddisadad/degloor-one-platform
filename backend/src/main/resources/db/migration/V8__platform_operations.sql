ALTER TABLE businesses ADD COLUMN administrative_status_note varchar(500);
ALTER TABLE businesses MODIFY status varchar(20) NOT NULL DEFAULT 'PENDING';
ALTER TABLE complaints
  ADD COLUMN priority varchar(12) NOT NULL DEFAULT 'NORMAL',
  ADD COLUMN assigned_admin_id char(36),
  ADD FOREIGN KEY (assigned_admin_id) REFERENCES users(id);

CREATE TABLE platform_settings (
  id integer PRIMARY KEY,
  public_notice varchar(300) NOT NULL DEFAULT '',
  support_sla_hours integer NOT NULL DEFAULT 48,
  revision bigint NOT NULL DEFAULT 0,
  updated_at datetime(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6)
) ENGINE=InnoDB;
INSERT INTO platform_settings(id) VALUES(1);
