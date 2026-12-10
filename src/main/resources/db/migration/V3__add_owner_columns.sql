-- =====================================================================
-- Jede Firma und jede Bewerbung gehört einem Nutzer.
--
-- Schritt 1 von 2 ("expand"): Die Spalten kommen erst einmal OHNE
-- NOT NULL dazu. Bestehende Zeilen hätten sonst keinen gültigen Wert,
-- und die Migration würde fehlschlagen. Zwischen V3 und V4 kann man die
-- vorhandenen Daten einem Nutzer zuordnen (im Profil "dev" macht das
-- db/devdata/V3_1). V4 macht die Spalten danach zur Pflicht.
-- =====================================================================

ALTER TABLE company
    ADD COLUMN owner_id BIGINT,
    ADD CONSTRAINT fk_company_owner FOREIGN KEY (owner_id) REFERENCES user_account (id);

-- Die Bewerbung bekommt den Besitzer zusätzlich zur Firma ("denormalisiert").
-- So kann die häufigste Abfrage ("meine Bewerbungen") direkt filtern, ohne
-- erst über die Firma zu gehen.
ALTER TABLE job_application
    ADD COLUMN owner_id BIGINT,
    ADD CONSTRAINT fk_job_application_owner FOREIGN KEY (owner_id) REFERENCES user_account (id);

CREATE INDEX idx_job_application_owner_id ON job_application (owner_id);
