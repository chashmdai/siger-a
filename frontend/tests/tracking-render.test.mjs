// Seguimiento de la gestion por folio (0.9.2, gate B01, D76) con el componente real renderizado en servidor (Vite
// ssrLoadModule + react-dom/server): estado actual en palabras, linea de tiempo con fechas y actuaciones, reservada
// marcada, "Abrir ficha" solo en registros legibles y el 404 como "Registro no disponible." sin mas detalle.
import {test, before, after} from 'node:test';
import assert from 'node:assert/strict';
import {fileURLToPath} from 'node:url';
import {createServer} from 'vite';
import {createElement} from 'react';
import {renderToStaticMarkup} from 'react-dom/server';

let vite, view;
before(async () => {
  vite = await createServer({root: fileURLToPath(new URL('..', import.meta.url)), server: {middlewareMode: true, hmr: false, ws: false}, appType: 'custom', logLevel: 'error'});
  view = await vite.ssrLoadModule('/src/features/search/Tracking.tsx');
});
after(async () => {await vite?.close();});

const UPR = {id: 1, code: 'UPR-REQ', name: 'Requerimientos', level: 'CENTRAL'};
const T0 = Date.UTC(2026, 11, 2, 15, 30);
const note = (id, summary, extra = {}) => ({id, effective_ms: T0, registered_ms: T0, author: 'Carla', action_label: null, rectifies_id: null, reserved: false, summary, truncated: false, ...extra});
const data = {
  anchor: {kind: 'REQ', id: 5},
  communication: {id: 3, folio: 'SIGER-000003', state: 'ENVIADA', channel: 'TELEFONO', external: false, received_ms: T0, origin: UPR, registered_by: 'Ana'},
  solicitations: [{id: 4, state: 'ASUMIDA', destination: UPR, receiver: 'Jefatura UPR-REQ', created_ms: T0, can_open: true}],
  requirements: [{id: 5, folio: 'REQ-A-000005', state: 'ABIERTO', relation: 'ORIGEN', principal: UPR, attention_user: 'Bea', created_ms: T0, closed_ms: null,
    notes: [note(11, 'Constancia del REQ'), note(12, 'Constancia reservada', {reserved: true, action_label: 'Oficio'})]}],
  cases: [{id: 7, folio: 'CAS-A-000007', state: 'EN_GESTION', requirement_id: 5, scope: UPR, responsible: 'Carla', created_ms: T0, closed_ms: null, notes: [note(21, 'x'.repeat(240), {truncated: true})]},
    {id: 8, folio: 'CAS-A-000008', state: 'CERRADO', requirement_id: 5, scope: UPR, responsible: 'Dani', created_ms: T0, closed_ms: T0, notes: []}],
  flows: [{id: 30, kind: 'COLABORACION', requirement_id: 5, origin: UPR, target: {id: 2, code: 'UPD', name: 'Direccion UPD', level: 'CENTRAL'}, created_ms: T0}],
};
const render = (d, error = '') => renderToStaticMarkup(createElement(view.TrackingView, {data: d, error}));

test('estado actual arriba y línea de tiempo de la cadena legible', () => {
  const html = render(data);
  assert.match(html, /role="status"><svg[^]*?<span class="tracking-state-label">Estado actual<\/span><strong>En gestión en el Caso CAS-A-000007 \(UPR-REQ · Requerimientos\)\.<\/strong>/);
  for (const folio of ['SIGER-000003', 'SOL 4', 'REQ-A-000005', 'CAS-A-000007', 'CAS-A-000008']) assert.ok(html.includes(folio), folio);
  const line = html.slice(html.indexOf('tracking-timeline'));
  assert.ok(line.indexOf('SIGER-000003') < line.indexOf('SOL 4') && line.indexOf('SOL 4') < line.indexOf('REQ-A-000005') && line.indexOf('REQ-A-000005') < line.indexOf('CAS-A-000007'), 'orden COM, SOL, REQ, Casos');
  assert.match(html, /<dt>Cerrado<\/dt>/, 'fecha de cierre del Caso cerrado');
  assert.match(html, /Colaboración pendiente<\/a> <span>UPR-REQ · Requerimientos → UPD · Direccion UPD/);
  assert.match(html, /Volver a la búsqueda/);
});

test('actuaciones con su resumen, corte marcado y reservada señalada', () => {
  const html = render(data);
  assert.match(html, /<summary>Actuaciones del Requerimiento <span class="panel-count">2<\/span><\/summary>/);
  assert.match(html, /<li class="reserved">[^]*?Carla · Oficio[^]*?Reservada[^]*?Constancia reservada<\/p>/);
  assert.ok(html.includes('x'.repeat(240) + '…'), 'resumen cortado con su marca');
  assert.match(html, /Sin actuaciones del Caso que puedas leer/);
});

test('Abrir ficha solo en registros legibles', () => {
  const html = render(data);
  for (const href of ['#COM/3', '#SOL/4', '#REQ/5', '#CAS/7', '#CAS/8']) assert.ok(html.includes(`href="${href}"`), href);
  assert.match(html, /aria-label="Abrir ficha de Requerimiento REQ-A-000005"/);
  const sinCom = render({...data, communication: null, solicitations: [{...data.solicitations[0], can_open: false}]});
  assert.ok(!sinCom.includes('href="#SOL/4"'), 'sin la COM la SOL no se abre');
  assert.ok(!sinCom.includes('href="#COM/'), 'sin enlace a la COM');
  assert.match(sinCom, /La comunicación de origen no está a tu alcance\./);
});

test('el 404 se muestra como «Registro no disponible.» sin más detalle', () => {
  const html = render(null, 'Registro no disponible.');
  assert.match(html, /Registro no disponible\./);
  assert.ok(!html.includes('tracking-timeline'), 'sin línea de tiempo');
  assert.match(render(null), /aria-busy="true"/);
});
