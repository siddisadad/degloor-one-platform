CREATE TABLE employer_profiles (
  id uuid PRIMARY KEY, user_id uuid NOT NULL UNIQUE REFERENCES users(id), city_id uuid NOT NULL REFERENCES cities(id),
  name varchar(150) NOT NULL, area varchar(100) NOT NULL, phone varchar(10) NOT NULL,
  description varchar(1000) NOT NULL, status varchar(20) NOT NULL DEFAULT 'PENDING' CHECK(status IN ('PENDING','APPROVED','REJECTED')),
  review_note varchar(500), created_at timestamptz NOT NULL DEFAULT now(), updated_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX employer_verification ON employer_profiles(status, updated_at DESC);
CREATE TABLE job_seeker_profiles (
  user_id uuid PRIMARY KEY REFERENCES users(id), city_id uuid NOT NULL REFERENCES cities(id),
  name varchar(100) NOT NULL, phone varchar(10) NOT NULL, skills varchar(500) NOT NULL,
  education varchar(250) NOT NULL, experience_years integer NOT NULL CHECK(experience_years BETWEEN 0 AND 60),
  summary varchar(1500) NOT NULL, alerts_enabled boolean NOT NULL DEFAULT false,
  alert_category varchar(80) NOT NULL DEFAULT '', updated_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX job_alert_matching ON job_seeker_profiles(city_id, lower(alert_category)) WHERE alerts_enabled;
CREATE TABLE jobs (
  id uuid PRIMARY KEY, employer_id uuid NOT NULL REFERENCES employer_profiles(id),
  title varchar(150) NOT NULL, category varchar(80) NOT NULL, area varchar(100) NOT NULL,
  description varchar(2000) NOT NULL, requirements varchar(1500) NOT NULL,
  employment_type varchar(20) NOT NULL CHECK(employment_type IN ('FULL_TIME','PART_TIME','CONTRACT','INTERNSHIP')),
  vacancies integer NOT NULL CHECK(vacancies BETWEEN 1 AND 100), salary_min numeric(12,2), salary_max numeric(12,2),
  CHECK((salary_min IS NULL AND salary_max IS NULL) OR (salary_min IS NOT NULL AND salary_max IS NOT NULL AND salary_min>=0 AND salary_max>=salary_min)),
  apply_by date NOT NULL, status varchar(20) NOT NULL DEFAULT 'DRAFT' CHECK(status IN ('DRAFT','PENDING','PUBLISHED','REJECTED','CLOSED','REMOVED')),
  review_note varchar(500), created_at timestamptz NOT NULL DEFAULT now(), updated_at timestamptz NOT NULL DEFAULT now(),
  published_at timestamptz
);
CREATE INDEX jobs_discovery ON jobs(status,apply_by,published_at DESC);
CREATE INDEX jobs_employer ON jobs(employer_id,updated_at DESC);
CREATE TABLE job_applications (
  id uuid PRIMARY KEY, job_id uuid NOT NULL REFERENCES jobs(id), seeker_id uuid NOT NULL REFERENCES job_seeker_profiles(user_id),
  candidate_snapshot jsonb NOT NULL, cover_note varchar(1000) NOT NULL,
  status varchar(20) NOT NULL DEFAULT 'APPLIED' CHECK(status IN ('APPLIED','SHORTLISTED','INTERVIEW','HIRED','REJECTED','WITHDRAWN')),
  created_at timestamptz NOT NULL DEFAULT now(), updated_at timestamptz NOT NULL DEFAULT now(),
  UNIQUE(job_id,seeker_id)
);
CREATE INDEX job_applications_job_status ON job_applications(job_id,status,created_at DESC);
CREATE INDEX job_applications_seeker ON job_applications(seeker_id,created_at DESC);
CREATE TABLE job_application_history (
  id uuid PRIMARY KEY, application_id uuid NOT NULL REFERENCES job_applications(id),
  status varchar(20) NOT NULL CHECK(status IN ('APPLIED','SHORTLISTED','INTERVIEW','HIRED','REJECTED','WITHDRAWN')),
  created_at timestamptz NOT NULL DEFAULT now(), UNIQUE(application_id,status)
);
