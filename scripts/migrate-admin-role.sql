-- Run after a database backup, before promoting the first administrator.
-- Hibernate ddl-auto:update does not reliably expand existing native ENUM values.
ALTER TABLE users MODIFY COLUMN role ENUM('USER','ADMIN') NOT NULL;
