// Rotulos de las respuestas del Formulario (0.9.9, D97): una sola fuente, lib/formulario-rotulos.json, que tambien lee el
// servidor para el correo a Distribucion. Los mismos casos que FormularioMailTest#rotulosDeLasRespuestasDeUnaSolaFuente:
// si la logica de una de las dos copias cambia, alguna de las dos pruebas falla.
import {test} from 'node:test';
import assert from 'node:assert/strict';
import {EXTERNAL_ROLE_LABELS, fieldLabel, fieldValue, REGIONS} from '../src/lib/formulario.ts';
import LABELS from '../src/lib/formulario-rotulos.json' with {type: 'json'};

test('los rotulos salen del archivo compartido', () => {
  assert.equal(REGIONS['05'], LABELS.regions['05']);
  assert.equal(EXTERNAL_ROLE_LABELS.AFECTADO_NNA, 'NNA afectado');
  for (const [key, label] of Object.entries(LABELS.fields)) assert.equal(fieldLabel(key), label, key);
});

test('los mismos casos que el correo a Distribucion', () => {
  const labels: [string, string][] = [['relato', 'Relato'], ['grupo-nna-2-cantidad', 'Grupo de NNA 2 · cantidad informada'],
    ['nna-secondary-other-network', 'Contacto alternativo · otra red social'], ['campo_nuevo-x', 'campo nuevo x']];
  for (const [key, label] of labels) assert.equal(fieldLabel(key), label, key);
  const values: [string, string, string][] = [['hechos-region', '05', 'Valparaíso'], ['nna-primary-method', 'unsafe', 'No tiene una forma segura de contacto'],
    ['riesgo', 'si', 'Sí'], ['relacion', 'madre', 'Madre'], ['relacion', 'vecina', 'vecina'], ['lugar', '', 'Sin dato'], ['tema', 'entrevista', 'Solicitud de entrevista']];
  for (const [key, value, shown] of values) assert.equal(fieldValue(key, value), shown, key + '=' + value);
});
