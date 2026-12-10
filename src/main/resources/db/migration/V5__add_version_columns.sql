-- =====================================================================
-- Optimistic Locking: eine Versionsnummer pro Zeile.
--
-- Hibernate erhöht sie bei jedem UPDATE und prüft dabei die alte Version:
--   UPDATE job_application SET ..., version = 4 WHERE id = 7 AND version = 3
-- Hat jemand die Zeile inzwischen geändert (version ist schon 4), trifft das
-- UPDATE keine Zeile, und Hibernate meldet einen Konflikt statt still zu
-- überschreiben.
--
-- DEFAULT 0 gibt allen bestehenden Zeilen eine Startversion. Mit NOT NULL
-- allein würde die Migration an vorhandenen Daten scheitern.
-- =====================================================================

ALTER TABLE company         ADD COLUMN version BIGINT NOT NULL DEFAULT 0;
ALTER TABLE job_application ADD COLUMN version BIGINT NOT NULL DEFAULT 0;
ALTER TABLE user_account    ADD COLUMN version BIGINT NOT NULL DEFAULT 0;
