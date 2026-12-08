import {useEffect, useState} from 'react';
import type {DragEvent} from 'react';
import type {Context} from '../../app/context';
import {Icon} from '../../components/Icon';
import type {IconName} from '../../components/Icon';
import {Callout, ErrorMessage, Panel, Skeleton} from '../../components/Primitives';
import type {Axis} from './FieldPicker';
import {FieldPicker} from './FieldPicker';
import type {Query, Result, StatsCatalog} from './statsModel';
import type {Period} from './statsModel';
import {BASIS_LABELS, chileDay, COMPARE_LABELS, dimOf, encodeRoute, errorText, fieldLabel, filterValues, fmtInt, GUIDED, guidedQuery, isMultiple, measureHelp, measureOf, MODE_HELP,
  MODE_LABELS, multipleIn, panoramaPeriod, PERCENT_LABELS, PERIOD_LABELS, periodLabel, periodStart, queryProblem, readResult, requestBody, RIGHTS_LEVELS, rightsTree,
  vigentItems} from './statsModel';
import type {QuickDraft} from './statsQuickModel';
import {ALL_LABEL, QUICK_MEASURES, quickFields, quickOptions, quickQuery} from './statsQuickModel';
import {useStat} from './statQuery';
import {queryTitle, ResultView} from './ResultView';
import {SavedViews} from './SavedViews';
import {ExportBar, FreezeButton} from './ExportBar';
import {postJson, request} from '../../lib/api';
import type {Row} from '../../lib/rows';
import {list, number} from '../../lib/rows';
import {Table} from '../../components/Table';
import {columnsFor, opener, PAGE_SIZE, Pager} from '../worklist/WorkspaceList';
import {RECORDS_NOTE, recordsBody, recordsGap, recordsKind, recordsSummary} from './statsRecordsModel';
import type {CutRow} from './cutsModel';
import {readCut} from './cutsModel';

/** Cortes que la cuenta cubre (GET /api/stats/cuts), para consultar o comparar; vacio si no hay o no se pudo leer. */
export function useCuts(enabled: boolean) {
  const [cuts, setCuts] = useState<CutRow[]>([]);
  useEffect(() => {
    if (!enabled) return;
    let alive = true;
    request<Row[]>('/stats/cuts').then(r => {if (alive) setCuts(r.map(readCut));}, () => {if (alive) setCuts([]);});
    return () => {alive = false;};
  }, [enabled]);
  return cuts;
}

const fold = (s: string) => s.normalize('NFD').replace(/[̀-ͯ]/g, '').toLocaleLowerCase('es-CL');
const AXIS_LABELS: Record<Axis, string> = {rows: 'Filas', columns: 'Columnas', filters: 'Filtros'};
const AXIS_ICONS: Record<Axis, IconName> = {rows: 'rows', columns: 'columns', filters: 'sliders'};
/** Icono de cada pregunta guiada (0.8.1, seccion 3.3): apoyo visual junto al texto. */
const GUIDED_ICONS: Record<string, IconName> = {cuantos: 'chart', via: 'chartBar', comparar: 'swap', figura: 'fileChart', 'casos-abiertos': 'briefcase', 'req-abiertos': 'folderCheck'};
const COUNTS = ['REQUERIMIENTOS_CON_VALOR', 'MENCIONES'];

/** Agrega un campo a filas, columnas o filtros (sale de los otros ejes; un filtro conserva sus valores). */
export function place(q: Query, axis: Axis, code: string): Query {
  const rows = q.rows.filter(c => c !== code), columns = q.columns.filter(c => c !== code);
  if (axis === 'filters') return {...q, rows, columns, filters: {...q.filters, [code]: q.filters[code] ?? []}};
  const filters = {...q.filters};
  return axis === 'rows' ? {...q, rows: [...rows, code], columns, filters} : {...q, rows, columns: [...columns, code], filters};
}
/** Mueve un campo dentro de su eje (teclado: subir y bajar). */
export function move(list: string[], code: string, delta: number) {
  const i = list.indexOf(code), j = i + delta;
  if (i < 0 || j < 0 || j >= list.length) return list;
  const out = [...list];
  [out[i], out[j]] = [out[j], out[i]];
  return out;
}
/** Medida coherente con los campos: con un campo de valores multiples, "con el valor" o "menciones"; sin el, ingresos. */
export function withMeasure(q: Query, measure: string): Query {
  const next = {...q, measure};
  if (q.percent === 'FILA' && next.rows.length === 0) next.percent = '';
  if (q.percent === 'COLUMNA' && next.columns.length === 0) next.percent = '';
  return next;
}

function FilterEditor({cat, catalog, code, values, set, close}: {cat: StatsCatalog; catalog: Context['catalog']; code: string; values: string[]; set: (v: string[]) => void; close: () => void}) {
  const [term, setTerm] = useState('');
  const all = filterValues(cat, catalog, code);
  const shown = all.filter(o => !term || fold(o.label).includes(fold(term))).slice(0, 200);
  const on = new Set(values);
  return <div className="stat-filter-editor" role="group" aria-label={'Valores de ' + fieldLabel(cat, code)}>
    {all.length > 12 && <label className="input-icon"><span className="sr-only">Buscar un valor</span><Icon name="search" size={18}/>
      <input type="search" placeholder="Buscar un valor" value={term} autoComplete="off" onChange={e => setTerm(e.target.value)}/></label>}
    <ul>{shown.map(o => <li key={o.code}><label className="check"><input type="checkbox" checked={on.has(o.code)}
      onChange={e => set(e.target.checked ? [...values, o.code] : values.filter(v => v !== o.code))}/><span>{o.label}</span></label></li>)}</ul>
    {shown.length < all.filter(o => !term || fold(o.label).includes(fold(term))).length && <p className="field-help">Escribe para ver más valores.</p>}
    <div className="actions"><button type="button" className="sm" onClick={close}>Listo</button>{values.length > 0 && <button type="button" className="sm ghost" onClick={() => set([])}>Quitar valores</button>}</div>
  </div>;
}

/** Periodo de consulta (D80): tipo y dia que lo identifica (o desde y hasta), con sus fechas explicitas. */
function PeriodFields({periods, period, today, set}: {periods: string[]; period: Period; today: string; set: (p: Period) => void}) {
  return <>
    <label><span>Periodo de consulta</span><select value={period.type} onChange={e => {
      const type = e.target.value;
      set(type === 'PERSONALIZADO' ? {...period, type, to: period.to ?? today} : {type, from: periodStart(type, period.from), ...(period.basis ? {basis: period.basis} : {})});
    }}>{periods.map(p => <option key={p} value={p}>{PERIOD_LABELS[p] ?? p}</option>)}</select></label>
    <label><span>{period.type === 'PERSONALIZADO' ? 'Desde' : 'Periodo que contiene el día'}</span><input type="date" value={period.from} required onChange={e => {
      if (!e.target.value) return;
      set({...period, from: period.type === 'PERSONALIZADO' ? e.target.value : periodStart(period.type, e.target.value)});
    }}/></label>
    {period.type === 'PERSONALIZADO' && <label><span>Hasta</span><input type="date" value={period.to ?? ''} min={period.from} required onChange={e => {if (e.target.value) set({...period, to: e.target.value});}}/></label>}
  </>;
}

/**
 * Consulta rapida (D79, B11): REQ constituidos o Casos con los filtros pertinentes a la medida (un valor o «Todos») y el
 * periodo de consulta. La cifra la calcula el servidor al pulsar «Calcular» (cada consulta queda auditada); cambiar algo la
 * descarta. «Abrir en Explorar» lleva la misma consulta, con sus graficos, vistas y descargas.
 */
function QuickQuery({ctx, cat, base}: {ctx: Context; cat: StatsCatalog; base: Period}) {
  const today = chileDay();
  const [draft, setDraft] = useState<QuickDraft>({measure: 'REQ_CONSTITUIDOS', period: base, values: {}});
  const [asked, setAsked] = useState<Row | null>(null);
  const [records, setRecords] = useState<Row | null>(null);
  const q = quickQuery(draft);
  const problem = queryProblem(cat, q);
  const body = problem ? null : requestBody(q, cat);
  const result = useStat(asked, ctx.user.id);
  const change = (next: QuickDraft) => {setDraft(next); setAsked(null); setRecords(null);};
  const kind = recordsKind(draft.measure);
  const r = asked && result.status === 'ok' && result.data ? readResult(result.data) : null;
  const unit = draft.measure === 'CASOS' ? 'Casos' : 'requerimientos constituidos (REQ)';
  return <Panel title="Consulta rápida" icon="search">
    <p className="field-help">Cuenta requerimientos o Casos de tu alcance con los filtros que elijas. La cifra la calcula SIGER al pulsar «Calcular».</p>
    <div className="form-grid stat-quick-grid">
      <label className="span-all"><span>Qué contar</span><select value={draft.measure} onChange={e => change({...draft, measure: e.target.value, values: {}})}>
        {QUICK_MEASURES.filter(m => measureOf(cat, m.code)).map(m => <option key={m.code} value={m.code}>{m.label}</option>)}</select>
        <small>{draft.measure === 'CASOS' ? 'Unidad, materia, sede o ámbito y estado son los del propio Caso, que pueden ser distintos de los del requerimiento.' : measureHelp(draft.measure)}</small></label>
      {quickFields(cat, draft.measure).map(f => <label key={f.dim}><span>{f.label}</span>
        <select value={draft.values[f.dim] ?? ''} onChange={e => change({...draft, values: {...draft.values, [f.dim]: e.target.value}})}>
          <option value="">{ALL_LABEL}</option>
          {quickOptions(cat, ctx.catalog, f.dim).map(o => <option key={o.code} value={o.code}>{o.label}</option>)}
        </select></label>)}
      <PeriodFields periods={cat.periods} period={draft.period} today={today} set={period => change({...draft, period})}/>
    </div>
    <p className="field-help">{periodLabel(draft.period)}</p>
    {problem && <Callout tone="info">{problem}</Callout>}
    <div className="actions">
      <button type="button" className="primary" disabled={!body} onClick={() => {setAsked(body); setRecords(null);}}><Icon name="chart" size={18}/>Calcular</button>
      <a className="button ghost" href={'#' + encodeRoute('explorar', q)}><Icon name="arrowRight" size={18}/>Abrir en consulta avanzada</a>
    </div>
    <div aria-live="polite">
      {asked && result.status === 'error' && <Callout tone="warn" title={result.status429 ? 'Hay otra consulta en curso' : 'No se pudo calcular'}>{result.error}</Callout>}
      {asked && result.status === 'loading' && <p className="field-help">Calculando…</p>}
      {r && <p className="stat-quick-figure"><strong>{fmtInt(r.grand.n)}</strong> {unit}</p>}
    </div>
    {r && kind && asked && !records && <div className="actions">
      <button type="button" onClick={() => setRecords(asked)}><Icon name="folder" size={18}/>Ver expedientes</button>
    </div>}
    {records && kind && <QuickRecords ctx={ctx} kind={kind} query={records} close={() => setRecords(null)}/>}
  </Panel>;
}

/**
 * Expedientes de la consulta rapida (B11b, D84): los REQ o Casos de la cifra que la cuenta puede abrir, con las filas, las
 * columnas, el orden, la paginacion y el enlace a la ficha de la bandeja. M y N los calcula el servidor en cada solicitud.
 * Es estado de la pantalla: al volver de una ficha no se conserva.
 */
function QuickRecords({ctx, kind, query, close}: {ctx: Context; kind: 'req' | 'cas'; query: Row; close: () => void}) {
  const [page, setPage] = useState(0), [data, setData] = useState<Row | null>(null), [busy, setBusy] = useState(true), [error, setError] = useState('');
  useEffect(() => {
    let active = true;
    setBusy(true);
    void postJson('/stats/records', recordsBody(query, page, PAGE_SIZE))
      .then(r => {if (active) {setData(r); setError('');}})
      .catch(e => {if (active) setError(errorText(e as Error & {status?: number}));})
      .finally(() => {if (active) setBusy(false);});
    return () => {active = false;};
  }, [query, page, ctx.user.id]);
  return <RecordsList ctx={ctx} kind={kind} data={data} busy={busy} error={error} go={setPage} close={close}/>;
}

/** Presentacion de la lista de expedientes (exportada para las pruebas de presentacion). */
export function RecordsList({ctx, kind, data, busy, error, go, close}: {ctx: Context; kind: 'req' | 'cas'; data: Row | null; busy: boolean; error: string; go: (page: number) => void; close: () => void}) {
  const readable = number(data ?? {}, 'readable'), counted = number(data ?? {}, 'counted'), page = number(data ?? {}, 'page');
  const gap = data ? recordsGap(readable, counted) : '';
  return <section className="stat-records" aria-labelledby="stat-records-title">
    <div className="stat-records-head">
      <h3 id="stat-records-title">{kind === 'req' ? 'Requerimientos' : 'Casos'} de la cifra</h3>
      <button type="button" className="sm ghost" onClick={close}><Icon name="close" size={16}/>Cerrar lista</button>
    </div>
    {data && <p className="stat-records-summary" aria-live="polite"><strong>{recordsSummary(readable, counted)}</strong></p>}
    {gap && <Callout tone="info">{gap}</Callout>}
    <p className="field-help">{RECORDS_NOTE}</p>
    {error && <ErrorMessage>{error}</ErrorMessage>}
    <div className="table-busy" aria-busy={busy}>
      {!data ? !error && <div className="table-skeleton" aria-label="Consultando expedientes" role="status">{Array.from({length: 4}, (_, i) => <span key={i} className="skeleton line"/>)}</div>
        : <Table rows={list(data, 'items')} columns={columnsFor(kind, ctx)} local={false} open={opener(kind, ctx)} emptyIcon={kind === 'req' ? 'folder' : 'briefcase'}
          empty={counted === 0 ? 'La cifra no tiene expedientes.' : 'Ninguno de estos expedientes está en tu lectura.'}
          emptyHint="Solo se muestran expedientes que puedes abrir."/>}
    </div>
    {readable > 0 && <Pager total={readable} page={page} size={PAGE_SIZE} busy={busy} go={go}/>}
  </section>;
}

/**
 * Explorar (DISENO 10.3): consulta rapida y accesos directos (B11, D79), campos por familia, filas y columnas por boton o arrastre, filtros como chips,
 * medida en lenguaje llano, selector de cifra, opciones avanzadas (fecha de analisis, modo temporal, comparacion y
 * propuestas), resultado con grafico y tabla, "Como leer esta cifra" y vistas guardadas. En derechos, una consulta por nivel.
 */
export default function Explore({ctx, cat, scope, query}: {ctx: Context; cat: StatsCatalog; scope: string; query: Query | null}) {
  const today = chileDay();
  const base = panoramaPeriod(today).period;
  const q = query;
  const [editing, setEditing] = useState(''), [over, setOver] = useState<Axis | ''>(''), [fieldsOpen, setFieldsOpen] = useState(false);
  const go = (next: Query) => {location.hash = encodeRoute('explorar', next);};
  const problem = q ? queryProblem(cat, q) : '';
  const body = q && !problem ? requestBody(q, cat) : null;
  const main = useStat(body, ctx.user.id);
  // Jerarquia de derechos: una consulta por nivel, con los mismos filtros, medida y columnas.
  const rightsRow = q && q.rows.length === 1 && (RIGHTS_LEVELS as readonly string[]).includes(q.rows[0]) && vigentItems(ctx.catalog, 'DERECHO').length > 0 && !q.compare;
  const [flat, setFlat] = useState(false);
  const levelBody = (dim: string) => rightsRow && !flat && q && !problem && dim !== q.rows[0] ? requestBody({...q, rows: [dim]}, cat) : null;
  const eje = useStat(levelBody('DERECHO_EJE'), ctx.user.id), der = useStat(levelBody('DERECHO'), ctx.user.id), sub = useStat(levelBody('DERECHO_SUBCATEGORIA'), ctx.user.id);
  const cuts = useCuts(cat.compares.includes('CORTE'));

  if (!q) return <section aria-label="Explorar" className="stat-start">
    <QuickQuery ctx={ctx} cat={cat} base={base}/>
    <h2 className="stat-section-title">Accesos directos</h2>
    <div className="stat-guided">{GUIDED.map(g => <button key={g.key} type="button" className="stat-guided-item" onClick={() => {
      if (g.key === 'figura') location.hash = encodeRoute('informes');
      else {const next = guidedQuery(g.key, base); if (next) go(next);}
    }}><span className="stat-guided-icon"><Icon name={GUIDED_ICONS[g.key] ?? 'chart'} size={22}/></span><strong>{g.label}</strong><span>{g.help}</span>
      <Icon name="arrowRight" size={18} className="stat-guided-go"/></button>)}</div>
    <div className="stat-guided-empty">
      <p className="field-help">También puedes partir de una consulta vacía y armarla con los campos.</p>
      <button type="button" onClick={() => go({...guidedQuery('cuantos', base)!, rows: []})}><Icon name="plus" size={18}/>Consulta vacía</button>
    </div>
    <SavedViews ctx={ctx} cat={cat} q={null}/>
  </section>;

  const add = (axis: Axis, code: string) => {
    go(place(q, axis, code));
    if (axis === 'filters') setEditing(code);
  };
  const drop = (axis: Axis) => (e: DragEvent) => {
    e.preventDefault();
    setOver('');
    const code = e.dataTransfer.getData('text/plain');
    if (dimOf(cat, code)) add(axis, code);
  };
  const zone = (axis: Axis) => ({onDragOver: (e: DragEvent) => {e.preventDefault(); setOver(axis);}, onDragLeave: () => setOver(''), onDrop: drop(axis)});
  const removeFrom = (axis: Axis, code: string) => {
    if (axis === 'filters') {const f = {...q.filters}; delete f[code]; go({...q, filters: f}); return;}
    const next = withMeasure({...q, [axis]: q[axis].filter(c => c !== code)}, q.measure);
    go(COUNTS.includes(next.measure) && multipleIn(cat, next).length === 0 ? {...next, measure: 'INGRESOS', mention: ''} : next);
  };
  const axisChips = (axis: 'rows' | 'columns') => q[axis].map((code, i) => <li key={code} className="stat-chip">
    <span>{fieldLabel(cat, code)}{isMultiple(cat, code) && <small> · valores múltiples</small>}</span>
    <span className="stat-chip-actions">
      <button type="button" className="icon-only sm" disabled={i === 0} aria-label={`Subir ${fieldLabel(cat, code)}`} onClick={() => go({...q, [axis]: move(q[axis], code, -1)})}><Icon name="left" size={14}/></button>
      <button type="button" className="icon-only sm" disabled={i === q[axis].length - 1} aria-label={`Bajar ${fieldLabel(cat, code)}`} onClick={() => go({...q, [axis]: move(q[axis], code, 1)})}><Icon name="right" size={14}/></button>
      <button type="button" className="icon-only sm" aria-label={`Pasar ${fieldLabel(cat, code)} a ${axis === 'rows' ? 'columnas' : 'filas'}`} onClick={() => add(axis === 'rows' ? 'columns' : 'rows', code)}><Icon name="swap" size={14}/></button>
      <button type="button" className="icon-only sm" aria-label={`Quitar ${fieldLabel(cat, code)}`} onClick={() => removeFrom(axis, code)}><Icon name="close" size={14}/></button>
    </span>
  </li>);
  const m = measureOf(cat, q.measure);
  const multiple = multipleIn(cat, q);
  const counting = multiple.length > 0 && ['INGRESOS', ...COUNTS].includes(q.measure);
  const basisOptions = cat.date_basis.filter(b => b !== 'CREACION_CASO' || q.measure === 'CASOS');
  const r = main.status === 'ok' && main.data ? readResult(main.data) : null;
  const levels: Partial<Record<string, Result>> = {};
  if (rightsRow && !flat && r) {
    levels[q.rows[0]] = r;
    for (const [dim, s] of [['DERECHO_EJE', eje], ['DERECHO', der], ['DERECHO_SUBCATEGORIA', sub]] as const) if (dim !== q.rows[0] && s.status === 'ok' && s.data) levels[dim] = readResult(s.data);
  }
  const treeReady = rightsRow && !flat && RIGHTS_LEVELS.every(d => levels[d]);
  const tree = treeReady ? rightsTree(levels as Record<typeof RIGHTS_LEVELS[number], Result>, ctx.catalog) : null;
  const levelError = [eje, der, sub].find(s => s.status === 'error')?.error;
  const onCut = q.cut ? cuts.find(c => c.id === q.cut) : undefined;
  const compareChoices = q.cut ? [] : cat.compares.filter(c => c !== 'CORTE');

  return <section aria-label="Explorar" className="stat-explore">
    <button type="button" className="stat-fields-toggle" aria-expanded={fieldsOpen} aria-controls="stat-campos" onClick={() => setFieldsOpen(!fieldsOpen)}>
      <Icon name="panel" size={18}/>Campos<Icon name="down" size={18} className="stat-fields-chevron"/></button>
    <FieldPicker cat={cat} q={q} add={add} open={fieldsOpen}/>
    <div className="stat-work">
      <Panel title="Consulta" icon="search">
        {q.cut && <Callout tone="info" title={`Cifras congeladas del corte ${onCut?.code ?? ''}`.trim()}>
          Son los valores del instante del corte{onCut ? ` (${onCut.title})` : ''}: no cambian aunque se corrijan los registros. Solo se usan los valores vigentes en ese instante.
          <div className="actions"><button type="button" className="sm" onClick={() => go({...q, cut: null})}>Volver a las cifras de hoy</button></div>
        </Callout>}
        <div className="form-grid">
          <label className="span-all"><span>Qué contar</span>
            <select value={counting && COUNTS.includes(q.measure) ? 'INGRESOS' : q.measure} onChange={e => go(withMeasure(q, e.target.value))}>
              {cat.measures.filter(x => !COUNTS.includes(x.code)).map(x => <option key={x.code} value={x.code}>{x.label}</option>)}
            </select>
            <small>{measureHelp(q.measure) || m?.label}</small>
          </label>
          {counting && <fieldset className="span-all stat-count"><legend>Con valores múltiples, contar</legend>
            {[['INGRESOS', 'Requerimientos con el valor'], ['MENCIONES', 'Menciones']].map(([code, label]) => <label key={code} className="check">
              <input type="radio" name="contar" checked={code === 'MENCIONES' ? q.measure === 'MENCIONES' : q.measure !== 'MENCIONES'} onChange={() => go(withMeasure(q, code === 'INGRESOS' ? 'REQUERIMIENTOS_CON_VALOR' : 'MENCIONES'))}/>
              <span>{label}</span></label>)}
            <small>El total muestra los requerimientos únicos: cada uno cuenta una vez aunque tenga varios valores.</small>
          </fieldset>}
          {q.measure === 'MENCIONES' && multiple.length > 1 && <label><span>Menciones de</span>
            <select value={q.mention} onChange={e => go({...q, mention: e.target.value})}><option value="">Elige un campo</option>{multiple.map(c => <option key={c} value={c}>{fieldLabel(cat, c)}</option>)}</select></label>}
          <label><span>Cifra</span><select value={q.percent} onChange={e => go({...q, percent: e.target.value})}>
            {['', ...cat.percents].map(p => <option key={p} value={p} disabled={(p === 'FILA' && q.rows.length === 0) || (p === 'COLUMNA' && q.columns.length === 0)}>{PERCENT_LABELS[p] ?? p}</option>)}
          </select></label>
          <label><span>Periodo de consulta</span><select value={q.period.type} onChange={e => {
            const type = e.target.value;
            go({...q, period: type === 'PERSONALIZADO' ? {...q.period, type, to: q.period.to ?? today} : {type, from: periodStart(type, q.period.from), ...(q.period.basis ? {basis: q.period.basis} : {})}});
          }}>{cat.periods.map(p => <option key={p} value={p}>{PERIOD_LABELS[p] ?? p}</option>)}</select></label>
          <label><span>{q.period.type === 'PERSONALIZADO' ? 'Desde' : 'Periodo que contiene el día'}</span><input type="date" value={q.period.from} required onChange={e => {
            if (!e.target.value) return;
            go({...q, period: {...q.period, from: q.period.type === 'PERSONALIZADO' ? e.target.value : periodStart(q.period.type, e.target.value)}});
          }}/></label>
          {q.period.type === 'PERSONALIZADO' && <label><span>Hasta</span><input type="date" value={q.period.to ?? ''} min={q.period.from} required onChange={e => {if (e.target.value) go({...q, period: {...q.period, to: e.target.value}});}}/></label>}
          <label><span>Comparar con</span><select value={q.compare} onChange={e => go({...q, compare: e.target.value, compareCut: e.target.value === 'CORTE' ? q.compareCut ?? null : null})}>
            <option value="">Sin comparación</option>
            {compareChoices.map(c => <option key={c} value={c}>{COMPARE_LABELS[c] ?? c}</option>)}
            {cat.compares.includes('CORTE') && cuts.length > 0 && <option value="CORTE">Un corte estadístico</option>}
          </select></label>
          {q.compare === 'CORTE' && <label><span>Corte</span><select value={q.compareCut ?? ''} onChange={e => go({...q, compareCut: e.target.value ? Number(e.target.value) : null})}>
            <option value="">Elige un corte</option>
            {cuts.filter(c => c.id !== q.cut).map(c => <option key={c.id} value={c.id}>{c.code}: {c.title} ({c.period})</option>)}
          </select><small>Se compara por celdas con el mismo periodo, con el alcance del corte.</small></label>}
        </div>
        <details className="disclosure">
          <summary><Icon name="layers" size={18}/>Opciones avanzadas <small>{BASIS_LABELS[q.period.basis || m?.default_date_basis || 'RECEPCION']}; {MODE_LABELS[q.mode]}</small><Icon name="down" size={18}/></summary>
          <div className="disclosure-body form-grid">
            <label><span>Fecha de análisis</span><select value={q.period.basis || m?.default_date_basis || 'RECEPCION'} onChange={e => go({...q, period: {...q.period, basis: e.target.value}})}>
              {basisOptions.map(b => <option key={b} value={b}>{BASIS_LABELS[b] ?? b}</option>)}</select></label>
            <label><span>Valores</span><select value={q.cut ? 'VIGENTE' : q.mode} disabled={!!q.cut} onChange={e => go({...q, mode: e.target.value})}>
              {cat.time_modes.map(t => <option key={t} value={t}>{MODE_LABELS[t] ?? t}</option>)}</select>
              <small>{q.cut ? 'Un corte tiene los valores vigentes en su instante.' : MODE_HELP[q.mode]}</small></label>
            {q.mode === 'FECHA' && !q.cut && <label><span>Fecha y hora (hora de Chile)</span><input type="datetime-local" value={q.asOf} max={today + 'T23:59'} onChange={e => go({...q, asOf: e.target.value})}/></label>}
            <label className="check span-all"><input type="checkbox" checked={q.proposals} onChange={e => go({...q, proposals: e.target.checked})}/>
              <span>Mostrar aparte las propuestas del Formulario pendientes de confirmar (nunca se suman a las cifras)</span></label>
          </div>
        </details>
        <div className="stat-axes">
          {(['rows', 'columns'] as const).map(axis => <div key={axis} className={'stat-axis' + (over === axis ? ' over' : '')} {...zone(axis)} aria-label={AXIS_LABELS[axis]} role="group">
            <h3><Icon name={AXIS_ICONS[axis]} size={16}/>{AXIS_LABELS[axis]}</h3>
            {q[axis].length ? <ul>{axisChips(axis)}</ul> : <p className="field-help">Usa el botón «{AXIS_LABELS[axis]}» de un campo o arrástralo aquí.</p>}
          </div>)}
          <div className={'stat-axis' + (over === 'filters' ? ' over' : '')} {...zone('filters')} aria-label="Filtros" role="group">
            <h3><Icon name="sliders" size={16}/>Filtros</h3>
            {Object.keys(q.filters).length ? <ul>{Object.entries(q.filters).map(([code, values]) => {
              const labels = filterValues(cat, ctx.catalog, code).filter(o => values.includes(o.code)).map(o => o.label);
              return <li key={code} className="stat-chip filter">
                <span>{fieldLabel(cat, code)}: {values.length === 0 ? 'elige valores' : labels.length <= 2 ? labels.join(', ') : `${labels.slice(0, 2).join(', ')} y ${labels.length - 2} más`}</span>
                <span className="stat-chip-actions">
                  <button type="button" className="sm ghost" aria-expanded={editing === code} onClick={() => setEditing(editing === code ? '' : code)}>Editar</button>
                  <button type="button" className="icon-only sm" aria-label={`Quitar el filtro ${fieldLabel(cat, code)}`} onClick={() => removeFrom('filters', code)}><Icon name="close" size={14}/></button>
                </span>
                {editing === code && <FilterEditor cat={cat} catalog={ctx.catalog} code={code} values={values} close={() => setEditing('')}
                  set={v => go({...q, filters: {...q.filters, [code]: v}})}/>}
              </li>;
            })}</ul> : <p className="field-help">Sin filtros: se cuentan todos los requerimientos de tu alcance.</p>}
            {Object.values(q.filters).some(v => v.length === 0) && <p className="field-help">Un filtro sin valores no se aplica.</p>}
          </div>
        </div>
        {rightsRow && <label className="check"><input type="checkbox" checked={!flat} onChange={e => setFlat(!e.target.checked)}/><span>Ver eje, derecho y subcategoría anidados</span></label>}
      </Panel>
      <Panel title="Resultado" icon="chart">
        {problem ? <Callout tone="info">{problem}</Callout>
          : main.status === 'error' ? <Callout tone="warn" title={main.status429 ? 'Hay otra consulta en curso' : 'No se pudo calcular'}>{main.error}
            <div className="actions"><button type="button" className="sm" onClick={main.refresh}><Icon name="refresh" size={16}/>Reintentar</button></div></Callout>
            : !r || (rightsRow && !flat && !treeReady && !levelError) ? <div aria-busy="true"><Skeleton lines={6} title/><p className="field-help">Calculando…</p></div>
              : <>
                {levelError && <ErrorMessage>{levelError}</ErrorMessage>}
                <ResultView cat={cat} catalog={ctx.catalog} q={q} r={r} at={main.at} refresh={main.refresh} scope={scope} levels={tree ? levels : undefined} tree={tree}
                  cutCode={onCut?.code} actions={body && <div className="stat-result-actions">
                    <ExportBar ctx={ctx} q={q} body={body} title={queryTitle(cat, q)}/>
                    <FreezeButton ctx={ctx} q={q}/>
                  </div>}/>
              </>}
      </Panel>
      <SavedViews ctx={ctx} cat={cat} q={problem ? null : q}/>
      <div className="actions"><button type="button" className="ghost" onClick={() => {location.hash = encodeRoute('explorar');}}><Icon name="arrowLeft" size={18}/>Otra pregunta</button></div>
    </div>
  </section>;
}
