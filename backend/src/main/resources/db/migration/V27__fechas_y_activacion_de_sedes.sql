-- SIGER 0.9.2 (gate B03; D44, DI-06): fechas independientes de cada sede regional. Aditiva y portable (H2 MODE=MySQL y
-- MySQL 8.4), sin CHECK. opens_ms (V11) sigue siendo la apertura proyectada. opened_day = apertura efectiva, dia en hora
-- de Chile con formato aaaa-mm-dd (como business_holiday.holiday_day, V13), que TI declara al activar y corrige con
-- motivo; activated_ms y activated_by = instante y cuenta de la activacion en SIGER; activation_reconstructed = la
-- activacion se cargo desde la auditoria (rutina de arranque con marcador), no se registro al activar.
ALTER TABLE org_scope ADD COLUMN opened_day CHAR(10);
ALTER TABLE org_scope ADD COLUMN activated_ms BIGINT;
ALTER TABLE org_scope ADD COLUMN activated_by BIGINT;
ALTER TABLE org_scope ADD COLUMN activation_reconstructed BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE org_scope ADD CONSTRAINT fk_scope_activated_by FOREIGN KEY (activated_by) REFERENCES staff(id);
