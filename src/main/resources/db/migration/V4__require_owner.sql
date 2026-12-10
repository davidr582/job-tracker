-- =====================================================================
-- Schritt 2 von 2 ("contract"): Ab jetzt MUSS jede Zeile einen Besitzer haben.
--
-- Achtung: Gäbe es noch Zeilen ohne owner_id, bricht diese Migration ab.
-- Das ist gewollt: lieber ein klarer Fehler beim Start als Daten, die
-- niemandem gehören und darum für niemanden sichtbar sind.
-- =====================================================================

ALTER TABLE company ALTER COLUMN owner_id SET NOT NULL;
ALTER TABLE job_application ALTER COLUMN owner_id SET NOT NULL;

-- Firmennamen müssen nicht mehr weltweit eindeutig sein, nur noch pro Nutzer:
-- Anna und Ben dürfen beide eine Firma "ACME GmbH" haben.
-- Der Index dieser Regel beginnt mit owner_id. Damit beschleunigt er auch
-- "alle Firmen von Nutzer X", ein eigener Index auf owner_id ist überflüssig.
ALTER TABLE company DROP CONSTRAINT uk_company_name;
ALTER TABLE company ADD CONSTRAINT uk_company_owner_name UNIQUE (owner_id, name);
