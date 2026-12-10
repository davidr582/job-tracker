-- =====================================================================
-- NUR im Profil "dev": Die Demo-Firmen und -Bewerbungen aus V1_1 gehören
-- ab jetzt dem Demo-Nutzer demo@example.com (Passwort: demo1234).
-- =====================================================================

UPDATE company
SET owner_id = (SELECT id FROM user_account WHERE email = 'demo@example.com')
WHERE owner_id IS NULL;

UPDATE job_application
SET owner_id = (SELECT id FROM user_account WHERE email = 'demo@example.com')
WHERE owner_id IS NULL;
