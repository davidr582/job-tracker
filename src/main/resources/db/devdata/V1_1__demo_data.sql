-- =====================================================================
-- Demo-Daten, NUR im Profil "dev" (siehe spring.flyway.locations).
-- Alle Firmen und Stellen sind frei erfunden.
-- =====================================================================

INSERT INTO company (name, website, location, created_at, updated_at) VALUES
    ('Nordlicht Software GmbH', 'https://example.com/nordlicht', 'Hamburg',   CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    ('Bergwerk Digital AG',     'https://example.com/bergwerk',  'München',   CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    ('Kaffeebohne Labs',        NULL,                            'Berlin',    CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    ('Rheinblick Versicherung', 'https://example.com/rheinblick','Köln',      CURRENT_TIMESTAMP, CURRENT_TIMESTAMP);

-- Die IDs der Firmen kennen wir nicht im Voraus (die Datenbank vergibt sie).
-- Deshalb holen wir sie per Unterabfrage über den Namen.
INSERT INTO job_application (position, company_id, status, job_url, applied_on, notes, created_at, updated_at) VALUES
    ('Junior Java Developer',   (SELECT id FROM company WHERE name = 'Nordlicht Software GmbH'), 'INTERVIEW', 'https://example.com/jobs/1', DATE '2026-11-03', 'Zweites Gespräch mit dem Teamlead geplant', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    ('Backend Engineer (m/w/d)',(SELECT id FROM company WHERE name = 'Nordlicht Software GmbH'), 'REJECTED',  NULL,                         DATE '2026-09-15', 'Absage nach Coding-Challenge',             CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    ('Softwareentwickler Java', (SELECT id FROM company WHERE name = 'Bergwerk Digital AG'),     'APPLIED',   'https://example.com/jobs/2', DATE '2026-11-28', NULL,                                       CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    ('Spring Boot Developer',   (SELECT id FROM company WHERE name = 'Bergwerk Digital AG'),     'SCREENING', NULL,                         DATE '2026-11-10', 'Telefonat mit Recruiterin am Freitag',      CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    ('Junior Backend Dev',      (SELECT id FROM company WHERE name = 'Kaffeebohne Labs'),        'WISHLIST',  'https://example.com/jobs/3', NULL,                'Startup, Remote möglich',                   CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    ('Java-Entwickler Versicherungssysteme', (SELECT id FROM company WHERE name = 'Rheinblick Versicherung'), 'OFFER', NULL,          DATE '2026-10-20', 'Angebot liegt vor, Frist bis 20.12.',      CURRENT_TIMESTAMP, CURRENT_TIMESTAMP);
