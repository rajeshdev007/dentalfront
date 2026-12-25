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
