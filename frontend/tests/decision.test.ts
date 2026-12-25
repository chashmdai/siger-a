// Banda de decision (0.9.4): solo presentacion. Ninguna accion habilitada por la ficha se pierde ni se duplica, y ninguna
// accion que la ficha no habilito aparece. Ademas, cada estado pone al frente la decision que corresponde.
import {test} from 'node:test';
import assert from 'node:assert/strict';
import type {Act, Decision, Plan} from '../src/features/detail/decisionModel.ts';
import {availableOf, blockerText, casePlan, closeCycle, comPlan, flowPlan, reqPlan, resolve, solPlan} from '../src/features/detail/decisionModel.ts';

const act = (label: string): Act => ({label, run: () => {}});
const acts = (ids: string[]) => Object.fromEntries(ids.map(id => [id, act(id)])) as Record<string, Act | undefined>;
const shown = (d: Decision | null) => d ? [d.primary?.label, ...d.secondary.map(a => a.label), ...d.more.flatMap(g => g.acts.map(a => a.label))].filter(Boolean) as string[] : [];
/** Todos los subconjuntos de una lista (pocas acciones: 2^n combinaciones). */
const subsets = (ids: string[]) => Array.from({length: 1 << ids.length}, (_, m) => ids.filter((_, i) => m & (1 << i)));

function exhaustive(ids: string[], plan: (available: Set<string>) => Plan | null, label: string) {
  for (const subset of subsets(ids)) {
    const map = acts(subset);
    const d = resolve(plan(availableOf(map)), map, 'x');
    const out = shown(d);
    assert.deepEqual([...out].sort(), [...subset].sort(), `${label}: ${subset.join(',') || '(ninguna)'} -> ${out.join(',')}`);
  }
}

const CASE_IDS = ['ACK', 'NOTE', 'TASK', 'MEMBER', 'REQUEST_CLOSE', 'WITHDRAW', 'CLOSE', 'REOPEN', 'ASSIGN', 'ERRONEOUS', 'MATTER', 'DERIVE', 'WAIT', 'RESUME', 'RETURN'];
test('Caso: toda accion habilitada aparece una sola vez, en cada estado', () => {
  for (const state of ['EN_GESTION', 'EN_REVISION', 'EN_ESPERA', 'CERRADO']) {
    // 15 acciones: se prueban todas las combinaciones de a lo mas 4 para acotar el tiempo, mas el conjunto completo.
    const small = subsets(CASE_IDS).filter(s => s.length <= 3);
    for (const subset of [...small, CASE_IDS]) {
      const map = acts(subset);
      const d = resolve(casePlan({state, pending_tasks: 0}, availableOf(map), {}), map, 'x');
      assert.deepEqual(shown(d).sort(), [...subset].sort(), `${state}: ${subset.join(',')}`);
    }
  }
});

test('Caso en revisión: la jefatura ve primero confirmar y devolver, con el fundamento del responsable', () => {
  const r = {state: 'EN_REVISION', history: [{action: 'CASE_REQUEST_CLOSE', note: 'Primera razón', at_ms: 1}, {action: 'CASE_REQUEST_CLOSE', note: 'Gestiones concluidas', at_ms: 5}]};
  const map = acts(['CLOSE', 'RETURN', 'NOTE', 'TASK', 'ASSIGN']);
  const d = resolve(casePlan(r, availableOf(map), {}), map, 'x')!;
  assert.equal(d.tone, 'decision');
  assert.equal(d.primary?.label, 'CLOSE');
  assert.deepEqual(d.secondary.map(a => a.label), ['RETURN']);
  assert.equal(d.evidence?.body, 'Gestiones concluidas', 'el último fundamento');
  assert.deepEqual(closeCycle({state: 'EN_REVISION', history: []}), {});
});

test('Cierre devuelto: observaciones del ciclo vigente, con autor y fecha, y contexto al volver a solicitar', () => {
  const returned = {id: 12, at_ms: 1760000000000, action: 'CASE_RETURN', actor: 'Jefatura de prueba', note: 'Completar antecedentes.'};
  const request = {id: 13, at_ms: 1760000000001, action: 'CASE_REQUEST_CLOSE', actor: 'Profesional de prueba', note: 'Antecedentes completados.'};
  const r = {state: 'EN_GESTION', is_owner: true, can_write: true, history: [], close_review_history: [returned]};
  const plan = casePlan(r, new Set(['NOTE', 'TASK', 'REQUEST_CLOSE']), {})!;
  assert.equal(plan.title, 'Solicitud de término devuelta');
  assert.equal(plan.evidence?.body, returned.note);
  assert.match(plan.evidence?.context ?? '', /Jefatura de prueba · .+/);
  assert.equal(plan.primary, 'NOTE');
  assert.ok(plan.secondary.includes('REQUEST_CLOSE'));
  assert.equal(casePlan({...r, can_write: false}, new Set(), {}), null);
  const review = casePlan({...r, state: 'EN_REVISION', close_review_history: [request, returned]}, new Set(['CLOSE', 'RETURN']), {})!;
  assert.equal(review.evidence?.body, request.note);
  assert.equal(review.previousReview?.body, returned.note);
  assert.deepEqual(closeCycle({...r, close_review_history: [{...request, action: 'CASE_WITHDRAW_CLOSE'}, returned]}), {});
  assert.deepEqual(closeCycle({...r, close_review_history: [{...request, action: 'CASO_REABIERTO'}, returned]}), {});
});

test('Caso: el responsable en revisión solo puede retirar; con asignación sin acuse, acusar va primero', () => {
  const waiting = acts(['WITHDRAW', 'NOTE']);
  const w = resolve(casePlan({state: 'EN_REVISION'}, availableOf(waiting), {}), waiting, 'x')!;
  assert.equal(w.tone, 'work');
  assert.equal(w.primary, undefined);
  assert.deepEqual(w.secondary.map(a => a.label), ['WITHDRAW']);
  const ack = acts(['ACK', 'NOTE', 'TASK']);
  assert.equal(resolve(casePlan({state: 'EN_GESTION'}, availableOf(ack), {}), ack, 'x')!.primary?.label, 'ACK');
  assert.equal(resolve(casePlan({state: 'EN_GESTION'}, new Set(), {}), {}, 'x'), null, 'sin facultades no hay banda');
});

test('Requerimiento, COM, SOL y Flujo: toda accion habilitada aparece una sola vez', () => {
  const REQ = ['OPEN_CASE', 'CLASSIFY', 'MATTER', 'COLLAB', 'TRANSFER', 'CLOSE', 'NOTE_NO_CASE', 'CLOSURE_PROPOSAL', 'REACTIVATE', 'RATIFY'];
  for (const state of ['ABIERTO', 'CERRADO']) for (const total of [0, 2]) for (const closeEnabled of [true, false])
    exhaustive(REQ, available => reqPlan({state, total_cases: total, open_cases: total ? 1 : 0}, available, {closeEnabled}), `REQ ${state} ${total} ${closeEnabled}`);
  exhaustive(['ROUTE', 'LINK', 'ASSUME', 'DISCARD'], comPlan, 'COM');
  exhaustive(['ASSUME_CASE', 'ASSUME', 'REDIRECT', 'RETURN', 'DISCARD', 'REDISTRIBUTE'], solPlan, 'SOL');
  exhaustive(['ACCEPT', 'REJECT', 'WITHDRAW'], available => flowPlan({state: 'PENDIENTE'}, available, 'Colaboración', ''), 'Flujo');
});

test('REQ cerrado con propuesta de cierre habilitada la muestra como accion principal y conserva reactivacion', () => {
  const map = acts(['CLOSURE_PROPOSAL', 'REACTIVATE']);
  const d = resolve(reqPlan({state: 'CERRADO', total_cases: 1, open_cases: 0}, availableOf(map), {closeEnabled: false}), map, 'x')!;
  assert.equal(d.primary?.label, 'CLOSURE_PROPOSAL');
  assert.deepEqual(d.secondary.map(a => a.label), ['REACTIVATE']);
  const onlyReactivate = acts(['REACTIVATE']);
  const d2 = resolve(reqPlan({state: 'CERRADO', total_cases: 1, open_cases: 0}, availableOf(onlyReactivate), {closeEnabled: false}), onlyReactivate, 'x')!;
  assert.equal(d2.primary?.label, 'REACTIVATE');
  assert.deepEqual(d2.secondary, []);
});

test('REQ sin Casos: definir el seguimiento; con Casos cerrados y cierre posible: cerrar', () => {
  const map = acts(['OPEN_CASE', 'CLASSIFY', 'CLOSE', 'COLLAB']);
  const none = resolve(reqPlan({state: 'ABIERTO', total_cases: 0, open_cases: 0}, availableOf(map), {closeEnabled: false}), map, 'x')!;
  assert.equal(none.title, 'Define el seguimiento de este Requerimiento');
  assert.equal(none.primary?.label, 'OPEN_CASE');
  const ready = resolve(reqPlan({state: 'ABIERTO', total_cases: 2, open_cases: 0}, availableOf(map), {closeEnabled: true}), map, 'x')!;
  assert.equal(ready.primary?.label, 'CLOSE');
  const busy = resolve(reqPlan({state: 'ABIERTO', total_cases: 2, open_cases: 1}, availableOf(map), {closeEnabled: false}), map, 'x')!;
  assert.equal(busy.tone, 'work');
  assert.match(busy.text ?? '', /1 Caso abierto de 2/);
});

test('COM por distribuir y SOL pendiente: la decisión va al frente; un flujo decidido no tiene banda', () => {
  const com = acts(['ROUTE', 'LINK', 'DISCARD']);
  assert.equal(resolve(comPlan(availableOf(com)), com, 'x')!.primary?.label, 'ROUTE');
  const sol = acts(['ASSUME_CASE', 'ASSUME', 'REDIRECT']);
  assert.equal(resolve(solPlan(availableOf(sol)), sol, 'x')!.primary?.label, 'ASSUME_CASE');
  assert.equal(flowPlan({state: 'ACEPTADA'}, new Set(['WITHDRAW']), 'Colaboración', ''), null);
});

test('condiciones de cierre: concordancia singular sin alterar el plural (0.9.8.B)', () => {
  assert.equal(blockerText('1 Casos abiertos.'), '1 Caso abierto.');
  assert.equal(blockerText('1 decisiones de continuidad pendientes.'), '1 decisión de continuidad pendiente.');
  assert.equal(blockerText('1 tareas pendientes.'), '1 tarea pendiente.');
  for (const plural of ['2 Casos abiertos.', '11 Casos abiertos.', '10 tareas pendientes.', '21 decisiones de continuidad pendientes.', 'Completa la materia.'])
    assert.equal(blockerText(plural), plural);
});

// 1.0.8 (D113): una entrega por recibir quedaba bajo una banda que pedia abrir un Caso.
test('REQ con una entrega por recibir: recibirla es la decision, aunque la jefatura tambien pueda abrir un Caso', () => {
  const r = {state: 'ABIERTO', total_cases: 0, open_cases: 0}, info = {closeEnabled: true, handoff: {from: 'Ana', to: 'Requerimientos', at: 'hoy', reason: 'Requiere evaluación'}};
  const acts = Object.fromEntries(['RECEIVE', 'RETURN_HANDOFF', 'WITHDRAW_HANDOFF', 'OPEN_CASE', 'CLASSIFY', 'CLOSE', 'COLLAB'].map(k => [k, {label: k, run() {}}]));
  const d = resolve(reqPlan(r, new Set(Object.keys(acts)), info), acts, 'x')!;
  assert.equal(d.tone, 'decision');
  assert.equal(d.primary?.label, 'RECEIVE');
  assert.deepEqual(d.secondary.map(a => a.label), ['RETURN_HANDOFF']);
  assert.equal(d.evidence?.body, 'Requiere evaluación');
  assert.deepEqual([d.primary!, ...d.secondary, ...d.more.flatMap(g => g.acts)].map(a => a.label).sort(), Object.keys(acts).sort(), 'ninguna accion se pierde');
  const own = {WITHDRAW_HANDOFF: acts.WITHDRAW_HANDOFF};
  assert.match(resolve(reqPlan(r, new Set(Object.keys(own)), info), own, 'x')!.text!, /Sigues a cargo hasta que la reciba/);
});

test('sin acciones propias, la Comunicacion y la Solicitud dicen que sigue y quien lo hace', () => {
  assert.match(resolve(comPlan(new Set(), 'NUEVA'), {}, 'x')!.text!, /No tienes nada pendiente aquí/);
  assert.match(resolve(comPlan(new Set(), 'ENVIADA'), {}, 'x')!.text!, /debe asumirla/);
  assert.equal(comPlan(new Set(), 'INVALIDA'), null);
  assert.match(resolve(solPlan(new Set(), {state: 'PENDIENTE', receiver: 'Dirección UPD'}), {}, 'x')!.text!, /^Dirección UPD debe/);
});
