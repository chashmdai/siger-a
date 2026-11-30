-- SIGER 0.9.1 (gate A02): estado del canal de solicitudes de antecedentes (InvitationChannel) en la vista de
-- integraciones de TI. Aditiva y portable (H2 MODE=MySQL y MySQL 8.4). Tabla propia con las mismas columnas y valores por
-- defecto que integration_status (V9), que no cambia: su CHECK de nombres no admite filas nuevas. Sin CHECK (hallazgo de
-- H2 de A00): la lista de nombres se valida en el codigo (Integrations.CHANNELS). Sin fila en integration_control: la
-- pausa del canal es la de FORMULARIO_PULL.
CREATE TABLE integration_channel_status (
 name VARCHAR(32) PRIMARY KEY,
 state VARCHAR(32) NOT NULL DEFAULT 'SIN_ACTIVIDAD',
 holder VARCHAR(36),
 cycles BIGINT NOT NULL DEFAULT 0,
 failures INT NOT NULL DEFAULT 0,
 last_cycle_ms BIGINT,
 last_success_ms BIGINT,
 next_ms BIGINT,
 last_error VARCHAR(64),
 updated_ms BIGINT NOT NULL DEFAULT 0
);
INSERT INTO integration_channel_status(name) VALUES('FORMULARIO_INVITACIONES');
