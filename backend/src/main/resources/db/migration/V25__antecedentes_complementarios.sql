-- SIGER 0.9.1 (gate A01): antecedentes complementarios (D58-D67) y correo al ciudadano (D68-D72).
-- Aditiva y portable (H2 MODE=MySQL y MySQL 8.4). Sin restricciones CHECK (hallazgo de H2 2.4.240 en A00): los estados
-- se validan en el codigo (Invitations, InvitationChannel, CitizenMail) y en sus pruebas.

-- Invitacion a aportar antecedentes (DISENO_0_9_1.md 2). Ningun sistema guarda el token en claro: aqui solo su huella;
-- el enlace con el token vive unicamente en citizen_mail.link hasta minimizarse.
CREATE TABLE case_invitation (
 id BIGINT AUTO_INCREMENT PRIMARY KEY,
 case_id BIGINT NOT NULL,
 requirement_id BIGINT NOT NULL,
 communication_id BIGINT NOT NULL,
 public_id CHAR(36) NOT NULL UNIQUE,
 token_sha256 CHAR(64) NOT NULL UNIQUE,
 expected_run VARCHAR(10) NOT NULL,
 request_text VARCHAR(1000) NOT NULL,
 contact_email VARCHAR(200) NOT NULL,
 folio VARCHAR(40) NOT NULL,
 restriction_confirmed BOOLEAN NOT NULL DEFAULT FALSE,
 created_by BIGINT NOT NULL,
 created_ms BIGINT NOT NULL,
 expires_ms BIGINT NOT NULL,
 state VARCHAR(16) NOT NULL,
 published_ms BIGINT,
 failed_ms BIGINT,
 expired_ms BIGINT,
 delivered_ms BIGINT,
 delivered_communication_id BIGINT,
 revoked_ms BIGINT,
 revoked_by BIGINT,
 revoke_cause VARCHAR(16),
 revision BIGINT NOT NULL DEFAULT 0,
 FOREIGN KEY(case_id) REFERENCES case_record(id),
 FOREIGN KEY(requirement_id) REFERENCES requirement(id),
 FOREIGN KEY(communication_id) REFERENCES communication(id),
 FOREIGN KEY(created_by) REFERENCES staff(id),
 FOREIGN KEY(revoked_by) REFERENCES staff(id)
);
CREATE INDEX ix_case_invitation_case ON case_invitation(case_id,state);
CREATE INDEX ix_case_invitation_state ON case_invitation(state,expires_ms);

-- Canal SIGER -> Formulario (DISENO_0_9_1.md 3): una orden CREAR y a lo mas una REVOCAR por invitacion. Sin token ni
-- texto: el cuerpo se arma al enviar desde case_invitation y es identico en cada reintento.
CREATE TABLE invitation_sync (
 id BIGINT AUTO_INCREMENT PRIMARY KEY,
 invitation_id BIGINT NOT NULL,
 operation VARCHAR(8) NOT NULL,
 state VARCHAR(16) NOT NULL,
 attempts INT NOT NULL DEFAULT 0,
 next_ms BIGINT NOT NULL,
 claim_id CHAR(36),
 lease_until_ms BIGINT,
 last_attempt_ms BIGINT,
 last_status INT,
 last_error VARCHAR(32),
 created_ms BIGINT NOT NULL,
 updated_ms BIGINT NOT NULL,
 finished_ms BIGINT,
 UNIQUE(invitation_id,operation),
 FOREIGN KEY(invitation_id) REFERENCES case_invitation(id)
);
CREATE INDEX ix_invitation_sync_due ON invitation_sync(state,next_ms);

-- Correo al ciudadano (traspaso H1 del GO de A00), separado de mail_outbox, que no cambia. Solo dos plantillas cerradas;
-- no guarda el cuerpo (se arma al enviar). link es el unico lugar del token en claro y se anula al minimizar.
CREATE TABLE citizen_mail (
 id BIGINT AUTO_INCREMENT PRIMARY KEY,
 template VARCHAR(32) NOT NULL,
 recipient VARCHAR(200) NOT NULL,
 case_id BIGINT NOT NULL,
 invitation_id BIGINT UNIQUE,
 link VARCHAR(300),
 correlation_id CHAR(36) NOT NULL UNIQUE,
 state VARCHAR(16) NOT NULL,
 attempts INT NOT NULL DEFAULT 0,
 next_ms BIGINT NOT NULL,
 claim_id CHAR(36),
 lease_until_ms BIGINT,
 last_phase VARCHAR(24),
 last_http INT,
 last_request_id VARCHAR(36),
 accepted_ms BIGINT,
 resolution VARCHAR(16),
 resolved_by BIGINT,
 resolved_ms BIGINT,
 requested_by BIGINT NOT NULL,
 created_ms BIGINT NOT NULL,
 updated_ms BIGINT NOT NULL,
 FOREIGN KEY(case_id) REFERENCES case_record(id),
 FOREIGN KEY(invitation_id) REFERENCES case_invitation(id),
 FOREIGN KEY(requested_by) REFERENCES staff(id)
);
CREATE INDEX ix_citizen_mail_due ON citizen_mail(state,next_ms);
CREATE INDEX ix_citizen_mail_case ON citizen_mail(case_id);

-- Intento de envio registrado antes de la red (como mail_attempt); lo usa A03.
CREATE TABLE citizen_mail_attempt (
 id BIGINT AUTO_INCREMENT PRIMARY KEY,
 mail_id BIGINT NOT NULL,
 claim_id CHAR(36) NOT NULL UNIQUE,
 address VARCHAR(200) NOT NULL,
 started_ms BIGINT NOT NULL,
 finished_ms BIGINT,
 state VARCHAR(16) NOT NULL,
 phase VARCHAR(24) NOT NULL,
 http_status INT,
 request_id VARCHAR(36),
 FOREIGN KEY(mail_id) REFERENCES citizen_mail(id)
);

-- Marca del aviso de cierre de gestion (DI-16): quien la dejo y cuando. Sin logica en A01 (la usa A03).
ALTER TABLE case_record ADD COLUMN close_notice_by BIGINT;
ALTER TABLE case_record ADD COLUMN close_notice_ms BIGINT;
