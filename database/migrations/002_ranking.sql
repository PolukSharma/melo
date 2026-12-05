-- Run ONCE on an existing database with Keith's feed integration, with Tomcat stopped.
-- Select melo (or melo_test) in your SQL client before running this file.
-- MySQL DDL commits as it runs; inspect partial failures before rerunning.
ALTER TABLE users ADD COLUMN ranking_version BIGINT NOT NULL DEFAULT 0;
ALTER TABLE ranked_entries ADD COLUMN tie_group_id BIGINT NULL DEFAULT NULL;
