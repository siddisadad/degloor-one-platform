CREATE TABLE employer_profiles (
  id char(36) PRIMARY KEY,
  user_id char(36) NOT NULL UNIQUE,
  city_id char(36) NOT NULL,
  name varchar(150) NOT NULL,
  area varchar(100) NOT NULL,
  phone varchar(10) NOT NULL,
  description varchar(1000) NOT NULL,
  status varchar(20) NOT NULL DEFAULT 'PENDING',
  review_note varchar(500),
  created_at datetime(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  updated_at datetime(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  FOREIGN KEY (user_id) REFERENCES users(id),
  FOREIGN KEY (city_id) REFERENCES cities(id)
) ENGINE=InnoDB;

CREATE TABLE job_seeker_profiles (
  user_id char(36) PRIMARY KEY,
  city_id char(36) NOT NULL,
  name varchar(100) NOT NULL,
  phone varchar(10) NOT NULL,
  skills varchar(500) NOT NULL,
  education varchar(250) NOT NULL,
  experience_years integer NOT NULL,
  summary varchar(1500) NOT NULL,
  alerts_enabled boolean NOT NULL DEFAULT false,
  alert_category varchar(80) NOT NULL DEFAULT '',
  updated_at datetime(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  FOREIGN KEY (user_id) REFERENCES users(id),
  FOREIGN KEY (city_id) REFERENCES cities(id)
) ENGINE=InnoDB;

CREATE TABLE jobs (
  id char(36) PRIMARY KEY,
  employer_id char(36) NOT NULL,
  title varchar(150) NOT NULL,
  category varchar(80) NOT NULL,
  area varchar(100) NOT NULL,
  description varchar(2000) NOT NULL,
  requirements varchar(1500) NOT NULL,
  employment_type varchar(20) NOT NULL,
  vacancies integer NOT NULL,
  salary_min decimal(12,2),
  salary_max decimal(12,2),
  apply_by date NOT NULL,
  status varchar(20) NOT NULL DEFAULT 'DRAFT',
  review_note varchar(500),
  created_at datetime(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  updated_at datetime(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  published_at datetime(6),
  FOREIGN KEY (employer_id) REFERENCES employer_profiles(id)
) ENGINE=InnoDB;

CREATE TABLE job_applications (
  id char(36) PRIMARY KEY,
  job_id char(36) NOT NULL,
  seeker_id char(36) NOT NULL,
  candidate_snapshot json NOT NULL,
  cover_note varchar(1000) NOT NULL,
  status varchar(20) NOT NULL DEFAULT 'APPLIED',
  created_at datetime(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  updated_at datetime(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  UNIQUE(job_id,seeker_id),
  FOREIGN KEY (job_id) REFERENCES jobs(id),
  FOREIGN KEY (seeker_id) REFERENCES job_seeker_profiles(user_id)
) ENGINE=InnoDB;

CREATE TABLE job_application_history (
  id char(36) PRIMARY KEY,
  application_id char(36) NOT NULL,
  status varchar(20) NOT NULL,
  created_at datetime(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  UNIQUE(application_id,status),
  FOREIGN KEY (application_id) REFERENCES job_applications(id)
) ENGINE=InnoDB;
