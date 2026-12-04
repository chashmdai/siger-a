-- 0.9.2 (B12, D81 y D82): aviso de cierre del REQ y plantilla de TI. Aditiva y portable (H2 MODE=MySQL y MySQL 8.4),
-- sin CHECK. Unica excepcion aprobada a la regla 4 del plan (2026-12-04): citizen_mail.case_id admite nulo, sin
-- cambiar su tipo ni su FK (el aviso del REQ no tiene Caso).
--
-- * close_notice_template: versiones inmutables de la plantilla (asunto, texto introductorio y firma). Cada guardado
--   de TI inserta una version nueva; ninguna se actualiza ni se borra. created_by nulo = sistema (la semilla de V29).
-- * close_notice_message: mensajes por tipo de gestion de cada version. kind ACTUACION (codigo de TIPO_ACTUACION) o
--   RESULTADO (resultado de la primera atencion); sort fija el orden en el correo.
-- * citizen_mail: requirement_id (REQ del aviso), closure_id (cierre efectivo; UNIQUE: un aviso por cierre),
--   notice_template_id (version con que se armo y se armara el correo) y notice_codes (mensajes elegidos,
--   KIND:CODIGO separados por coma). El cuerpo no se guarda: se arma al reservar desde la version guardada.
-- Las filas existentes no se rellenan.

ALTER TABLE citizen_mail MODIFY case_id BIGINT NULL;

CREATE TABLE close_notice_template (
 id BIGINT AUTO_INCREMENT PRIMARY KEY,
 version INT NOT NULL UNIQUE,
 subject VARCHAR(150) NOT NULL,
 intro VARCHAR(1000) NOT NULL,
 signature VARCHAR(1000) NOT NULL,
 created_by BIGINT,
 created_ms BIGINT NOT NULL,
 FOREIGN KEY(created_by) REFERENCES staff(id)
);

CREATE TABLE close_notice_message (
 template_id BIGINT NOT NULL,
 kind VARCHAR(16) NOT NULL,
 code VARCHAR(40) NOT NULL,
 sort INT NOT NULL,
 body VARCHAR(300) NOT NULL,
 PRIMARY KEY(template_id,kind,code),
 FOREIGN KEY(template_id) REFERENCES close_notice_template(id)
);

INSERT INTO close_notice_template(version,subject,intro,signature,created_by,created_ms) VALUES(1,
 'Defensoría de la Niñez: cierre de gestión',
 'Le informamos que la gestión de su presentación ha finalizado. Ante cualquier consulta, comuníquese con la Defensoría de la Niñez indicando el folio de su presentación.',
 'Defensoría de la Niñez',NULL,0);

ALTER TABLE citizen_mail ADD COLUMN requirement_id BIGINT;
ALTER TABLE citizen_mail ADD COLUMN closure_id BIGINT;
ALTER TABLE citizen_mail ADD COLUMN notice_template_id BIGINT;
ALTER TABLE citizen_mail ADD COLUMN notice_codes VARCHAR(1000);
ALTER TABLE citizen_mail ADD CONSTRAINT fk_citizen_mail_requirement FOREIGN KEY(requirement_id) REFERENCES requirement(id);
ALTER TABLE citizen_mail ADD CONSTRAINT fk_citizen_mail_closure FOREIGN KEY(closure_id) REFERENCES closure_record(id);
ALTER TABLE citizen_mail ADD CONSTRAINT fk_citizen_mail_template FOREIGN KEY(notice_template_id) REFERENCES close_notice_template(id);
CREATE UNIQUE INDEX ux_citizen_mail_closure ON citizen_mail(closure_id);
CREATE INDEX ix_citizen_mail_requirement ON citizen_mail(requirement_id);
