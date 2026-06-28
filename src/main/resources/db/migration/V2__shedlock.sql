-- ShedLock distributed lock table.
-- Ensures only one replica runs each @Scheduled task at a time.
-- Required by shedlock-provider-jdbc-template.
CREATE TABLE shedlock (
  name       VARCHAR2(64)  NOT NULL,
  lock_until TIMESTAMP     NOT NULL,
  locked_at  TIMESTAMP     NOT NULL,
  locked_by  VARCHAR2(255) NOT NULL,
  CONSTRAINT pk_shedlock PRIMARY KEY (name)
);
