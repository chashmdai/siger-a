-- SIGER 1.0.0 (D102): estructura administrable. Aditiva y portable (H2 MODE=MySQL y MySQL 8.4), sin CHECK.
-- receives: la Direccion de la unidad recibe SOL, colaboraciones, transferencias, derivaciones, entregas a jefatura y el
-- principal de Nueva atencion; traslada a datos la lista fija de Access (UPR, UPD, UEP y UGI) sin cambiar el
-- comportamiento. revision: concurrencia optimista de UNIT_UPDATE. No es parametrizacion institucional (D103).
ALTER TABLE org_unit ADD COLUMN receives BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE org_unit ADD COLUMN revision BIGINT NOT NULL DEFAULT 0;
UPDATE org_unit SET receives=TRUE WHERE code IN ('UPR','UPD','UEP','UGI');
