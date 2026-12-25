CREATE TABLE IF NOT EXISTS app_user (
  practice_id UUID NOT NULL,
  id UUID NOT NULL,
  name VARCHAR(200) NOT NULL,
  email VARCHAR(200) NOT NULL UNIQUE,
  role VARCHAR(20) NOT NULL,
  password_hash VARCHAR(200),
  code_secret VARCHAR(100) NOT NULL,
  link_hash VARCHAR(64) UNIQUE,
  invited_at TIMESTAMP WITH TIME ZONE NOT NULL,
  failures INT NOT NULL,
  locked_until TIMESTAMP WITH TIME ZONE,
  PRIMARY KEY (practice_id, id)
);
CREATE TABLE IF NOT EXISTS app_session (
  token_hash VARCHAR(64) PRIMARY KEY,
  practice_id UUID NOT NULL,
  user_id UUID NOT NULL,
  state VARCHAR(20) NOT NULL,
  started_at TIMESTAMP WITH TIME ZONE NOT NULL,
  last_used_at TIMESTAMP WITH TIME ZONE NOT NULL,
  FOREIGN KEY (practice_id, user_id) REFERENCES app_user (practice_id, id)
);
CREATE TABLE IF NOT EXISTS location (
  practice_id UUID NOT NULL,
  id UUID NOT NULL,
  kind VARCHAR(20) NOT NULL,
  name VARCHAR(200) NOT NULL,
  PRIMARY KEY (practice_id, id)
);
CREATE TABLE IF NOT EXISTS patient (
  practice_id UUID NOT NULL,
  id UUID NOT NULL,
  name VARCHAR(200) NOT NULL,
  birth_date DATE NOT NULL,
  first_service_date DATE,
  PRIMARY KEY (practice_id, id)
);
CREATE TABLE IF NOT EXISTS patient_location (
  practice_id UUID NOT NULL,
  patient_id UUID NOT NULL,
  location_id UUID NOT NULL,
  from_date DATE NOT NULL,
  to_date DATE,
  FOREIGN KEY (practice_id, patient_id) REFERENCES patient (practice_id, id),
  FOREIGN KEY (practice_id, location_id) REFERENCES location (practice_id, id)
);
CREATE TABLE IF NOT EXISTS coverage (
  practice_id UUID NOT NULL,
  patient_id UUID NOT NULL,
  payer VARCHAR(20) NOT NULL,
  member_id VARCHAR(50),
  FOREIGN KEY (practice_id, patient_id) REFERENCES patient (practice_id, id)
);
CREATE TABLE IF NOT EXISTS audit_entry (
  id UUID PRIMARY KEY,
  practice_id UUID NOT NULL,
  user_id UUID NOT NULL,
  event VARCHAR(50) NOT NULL,
  subject_id UUID,
  at TIMESTAMP WITH TIME ZONE NOT NULL
);
CREATE TABLE IF NOT EXISTS sign_in_entry (
  id UUID PRIMARY KEY,
  practice_id UUID,
  email VARCHAR(200) NOT NULL,
  event VARCHAR(50) NOT NULL,
  at TIMESTAMP WITH TIME ZONE NOT NULL
);
