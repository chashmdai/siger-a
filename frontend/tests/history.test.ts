// Presentacion de la historia (0.9.4): codigos derivados con tildes y notas legibles, sin alterar lo guardado.
import {test} from 'node:test';
import assert from 'node:assert/strict';
import {humanize} from '../src/lib/labels.ts';
import {historyNote} from '../src/features/detail/historyModel.ts';

test('un codigo sin etiqueta se muestra con ortografia completa', () => {
  assert.equal(humanize('ATENCION_INICIADA', {}), 'Atención iniciada');
  assert.equal(humanize('ACTUACION_REGISTRADA', {}), 'Actuación registrada');
  assert.equal(humanize('FUNCION_REVOCADA', {}), 'Función revocada');
  assert.equal(humanize('REQ_CLASSIFY', {}), 'REQ classify', 'las siglas siguen en mayúsculas');
  assert.equal(humanize('EN_REVISION'), 'En revisión de cierre', 'la etiqueta explícita manda');
});

test('las notas de la historia se leen sin codigos', () => {
  const scope = (id: number) => ({4: 'Requerimientos / Atención de Personas'})[id] ?? 'Ámbito ' + id;
  assert.equal(historyNote('Canal CORREO', scope), 'Canal: Correo');
  assert.equal(historyNote('-> MEDIANA. Clasificación inicial', scope), '→ Mediana. Clasificación inicial');
  assert.equal(historyNote('Destino 4. Requiere Caso', scope), 'Destino: Requerimientos / Atención de Personas. Requiere Caso');
  assert.equal(historyNote('Gestiones concluidas, solicito revisión', scope), 'Gestiones concluidas, solicito revisión', 'el texto libre no cambia');
});

test('la nota de clasificación nombra las variables en vez de sus códigos (el texto guardado no cambia)', () => {
  const note = 'Variables: DERECHO, CONTEXTO, CARACTERIZACION, ROL_ESTADO, GRUPO_PRIORITARIO.';
  assert.equal(historyNote(note, () => ''), 'Variables: derechos, contexto, caracterización de la vulneración, rol del Estado, grupos prioritarios.');
  assert.equal(historyNote('Variables: DERECHO', () => ''), 'Variables: derechos');
});
