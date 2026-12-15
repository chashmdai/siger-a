-- 1.0.1: continuidad operativa regional (subrogancias indefinidas, revision periodica y autocierre autorizado).
-- Migracion aditiva y portable (H2 MODE=MySQL y MySQL 8.4), sin CHECK.
ALTER TABLE substitution ADD COLUMN indefinite BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE substitution ADD COLUMN allow_self_closure BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE substitution ADD COLUMN review_day VARCHAR(10);
