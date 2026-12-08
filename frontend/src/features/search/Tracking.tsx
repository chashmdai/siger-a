import {useEffect, useState} from 'react';
import type {ReactNode} from 'react';
import {request} from '../../lib/api';
import type {Row} from '../../lib/rows';
import {list, number, obj, text, when} from '../../lib/rows';
import {FLOW_LABELS, humanize, KIND_LABELS} from '../../lib/labels';
import {Kind, Status} from '../../components/Status';
import {Icon} from '../../components/Icon';
import {EmptyState, ErrorMessage, PageHeader, Skeleton} from '../../components/Primitives';
import {scopeLabel, SEARCH_ROUTE} from './searchModel';
import {caseFacts, casesOf, comFacts, currentState, errorText, flowsOf, noteMeta, noteText, orphanCases, recordHref, reqFacts, solFacts, TRACKING_LEAD} from './trackingModel';

/**
 * Seguimiento de la gestion por folio (0.9.2, gate B01, D76): estado actual en palabras y linea de tiempo de la cadena
 * legible (COM de origen, SOL, REQ con sus actuaciones y cada Caso con las suyas). Solo lectura; "Abrir ficha" lleva a
 * la ficha completa de cada registro. La ruta lleva solo el tipo y el id interno del registro de partida.
 */
export default function Tracking({kind, id}: {kind: string; id: number}) {
  const [data, setData] = useState<Row | null>(null), [error, setError] = useState('');
  useEffect(() => {
    let live = true;
    setData(null); setError('');
    request<Row>(`/tracking/${kind}/${id}`).then(r => {if (live) setData(r);}).catch(e => {if (live) setError(errorText((e as Error).message));});
    return () => {live = false;};
  }, [kind, id]);
  return <TrackingView data={data} error={error}/>;
}

/** Vista sin efectos (tambien para el render en servidor de las pruebas). */
export function TrackingView({data, error}: {data: Row | null; error: string}) {
  const back = <a className="button ghost sm" href={'#' + SEARCH_ROUTE}><Icon name="arrowLeft" size={16}/>Volver a la búsqueda</a>;
  const header = <PageHeader eyebrow={<><Icon name="history" size={14}/>Seguimiento</>} title="Seguimiento de la gestión" lead={TRACKING_LEAD} aside={back}/>;
  if (error) return <section className="tracking-page">{header}<ErrorMessage>{error}</ErrorMessage></section>;
  if (!data) return <section className="tracking-page">{header}<div aria-busy="true" aria-label="Cargando seguimiento"><Skeleton title lines={4}/></div></section>;
  const state = currentState(data), com = data.communication ? obj(data, 'communication') : null;
  const sols = list(data, 'solicitations'), reqs = list(data, 'requirements'), orphans = orphanCases(data);
  return <section className="tracking-page">
    {header}
    <div className={'tracking-state tracking-state-' + state.tone} role="status">
      <Icon name={state.tone === 'open' ? 'clock' : state.tone === 'closed' ? 'checkCircle' : 'info'} size={20}/>
      <div><span className="tracking-state-label">Estado actual</span><strong>{state.text}</strong></div>
    </div>
    <ol className="tracking-timeline" aria-label="Registros de la gestión">
      {com ? <Item kind="COM" row={com} title={text(com, 'folio')} facts={comFacts(com)}/>
        : <li className="tracking-item muted" data-kind="COM"><Kind kind="COM"/><span>La comunicación de origen no está a tu alcance.</span></li>}
      {sols.map(s => <Item key={'s' + number(s, 'id')} kind="SOL" row={s} title={'SOL ' + number(s, 'id')} facts={solFacts(s)}/>)}
      {reqs.map(r => <Item key={'r' + number(r, 'id')} kind="REQ" row={r} title={text(r, 'folio')} facts={reqFacts(r)}
        tag={text(r, 'relation') === 'ANTECEDENTE' ? 'Recibida como antecedente' : undefined}>
        <Notes notes={list(r, 'notes')} owner="del Requerimiento"/>
        {flowsOf(data, number(r, 'id')).map(f => <p key={'f' + number(f, 'id')} className="tracking-flow">
          <Kind kind="FLUJO"/><a href={`#FLUJO/${number(f, 'id')}`}>{FLOW_LABELS[text(f, 'kind')] ?? humanize(text(f, 'kind'))} pendiente</a>{' '}
          <span>{scopeLabel(f.origin)} → {scopeLabel(f.target)} · solicitada {when(f.created_ms)}</span>
        </p>)}
        {casesOf(data, number(r, 'id')).length > 0 && <ol className="tracking-timeline nested" aria-label={'Casos de ' + text(r, 'folio')}>
          {casesOf(data, number(r, 'id')).map(c => <CaseItem key={'c' + number(c, 'id')} row={c}/>)}
        </ol>}
      </Item>)}
      {orphans.map(c => <CaseItem key={'c' + number(c, 'id')} row={c}/>)}
    </ol>
  </section>;
}

function CaseItem({row}: {row: Row}) {
  return <Item kind="CAS" row={row} title={text(row, 'folio')} facts={caseFacts(row)}><Notes notes={list(row, 'notes')} owner="del Caso"/></Item>;
}

function Item({kind, row, title, facts, tag, children}: {kind: string; row: Row; title: string; facts: [string, string][]; tag?: string; children?: ReactNode}) {
  const href = recordHref(kind, row);
  return <li className="tracking-item" data-kind={kind}>
    <div className="tracking-item-head">
      <Kind kind={kind}/><strong className="folio">{title}</strong><Status value={row.state}/>{tag && <span className="chip">{tag}</span>}
      {href && <a className="button ghost sm tracking-open" href={href} aria-label={`Abrir ficha de ${KIND_LABELS[kind] ?? kind} ${title}`}>Abrir ficha<Icon name="arrowRight" size={16}/></a>}
    </div>
    <dl className="tracking-facts">{facts.map(([label, value]) => <div key={label}><dt>{label}</dt><dd>{value}</dd></div>)}</dl>
    {children}
  </li>;
}

function Notes({notes, owner}: {notes: Row[]; owner: string}) {
  if (notes.length === 0) return <EmptyState compact icon="file" title={'Sin actuaciones ' + owner + ' que puedas leer'}/>;
  return <details className="tracking-notes" open={notes.length <= 3}>
    <summary>Actuaciones {owner} <span className="panel-count">{notes.length}</span></summary>
    <ol className="timeline">
      {notes.map(n => <li key={number(n, 'id')} className={n.reserved === true ? 'reserved' : undefined}>
        <div className="timeline-head">
          <span className="timeline-meta">{noteMeta(n)}{n.rectifies_id != null ? ` · Rectifica #${n.rectifies_id}` : ''}</span>
          {n.reserved === true && <Status value="RESERVADA"/>}
        </div>
        <p className="timeline-body preserve">{noteText(n)}</p>
      </li>)}
    </ol>
  </details>;
}
