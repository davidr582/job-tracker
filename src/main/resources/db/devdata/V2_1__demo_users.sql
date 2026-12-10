-- =====================================================================
-- Demo-Konten, NUR im Profil "dev".
--
--   demo@example.com  / demo1234   (Rolle USER)
--   admin@example.com / admin1234  (Rolle ADMIN)
--
-- Die Hashes wurden mit BCryptPasswordEncoder erzeugt. Diese Passwörter sind
-- öffentlich (sie stehen ja hier) und dürfen nie auf einem echten Server landen.
-- =====================================================================

INSERT INTO user_account (email, password_hash, role, created_at, updated_at) VALUES
    ('demo@example.com',  '$2a$10$vQJJhPfUkm4FkQnOAW/dEeZWmWUhP032hFhJK4Jv31rCM013pTD/.', 'USER',  CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    ('admin@example.com', '$2a$10$NVVEU677bIKQOyb.MGZ5vuoqO6HSb7r9AV0KzNoILFncZPhCFVi.O', 'ADMIN', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP);
