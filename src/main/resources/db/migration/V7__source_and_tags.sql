-- =====================================================================
-- Quelle einer Bewerbung (woher kam die Stelle?) und freie Tags.
-- =====================================================================

-- Nullable: Bei alten Bewerbungen ist die Quelle unbekannt.
ALTER TABLE job_application ADD COLUMN source VARCHAR(30);

-- Tags als eigene Tabelle: eine Zeile pro (Bewerbung, Tag).
-- Der Primärschlüssel aus beiden Spalten verhindert doppelte Tags an einer Bewerbung.
CREATE TABLE job_application_tag (
    application_id BIGINT      NOT NULL,
    tag            VARCHAR(50) NOT NULL,
    CONSTRAINT pk_job_application_tag PRIMARY KEY (application_id, tag),
    CONSTRAINT fk_job_application_tag_application
        FOREIGN KEY (application_id) REFERENCES job_application (id) ON DELETE CASCADE
);

-- Für den Filter ?tag=remote: alle Bewerbungen mit einem bestimmten Tag finden.
-- (Der Primärschlüssel-Index beginnt mit application_id und hilft dabei nicht.)
CREATE INDEX idx_job_application_tag_tag ON job_application_tag (tag);
