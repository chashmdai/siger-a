import {useEffect, useState} from 'react';
import type {KeyboardEvent} from 'react';
import {postJson} from '../../lib/api';
import type {Row} from '../../lib/rows';
import {list, number, text} from '../../lib/rows';
import {Icon} from '../../components/Icon';
import {Kind, Status} from '../../components/Status';
import {Callout} from '../../components/Primitives';
import {LabeledField} from '../../components/LabeledField';
import {apiBody, formatRun, interpretation, scopeLabel, searchable, SHORT_HINT, tooShort} from '../search/searchModel';
import type {LinkChoice, ReqOption} from './linkModel';
import {comRuns, EXACT_HELP, EXACT_LABEL, FOLIO_MAX, listChoice, NO_RESULTS, NO_SEARCH_RESULTS, pickedFolio, pickFromList, reqOptions, typeExact, SUGGESTED_HELP, SUGGESTED_TITLE} from './linkModel';

/** Busqueda en el buscador institucional (POST /api/search): el termino va solo en el cuerpo, nunca en la pestana. */
const search = (q: string, as?: string) => postJson('/search', apiBody({q, as}, new Date()));

/** Lista de REQ elegibles con sus Casos; marcado = el folio elegido (radio). */
export function ReqOptions({options, value, onChange, disabled, name}: {options: ReqOption[]; value: string; onChange: (option: ReqOption) => void; disabled: boolean; name: string}) {
  return <ul className="link-options">
    {options.map(o => <li key={o.id}>
      <label className={'link-option' + (value === o.folio ? ' selected' : '')}>
        <input type="radio" name={name} checked={value === o.folio} disabled={disabled} onChange={() => onChange(o)}/>
        <span className="link-option-main">
          <span className="link-option-head"><Kind kind="REQ"/><span className="folio">{o.folio}</span> <Status value={o.state}/></span>
          <small>{scopeLabel(o.principal)}</small>
          {o.cases.length > 0 ? <ul className="link-option-cases">{o.cases.map(c => <li key={c.id}><Kind kind="CAS"/><span className="folio">{c.folio}</span> <Status value={c.state}/>{c.responsible && <small> · {c.responsible}</small>}</li>)}</ul>
            : <small className="muted">Sin Casos que puedas leer.</small>}
        </span>
      </label>
    </li>)}
  </ul>;
}

/**
 * Selector de antecedentes (0.9.2, D75, B02): sugeridos por los RUN de la COM ("Posibles gestiones relacionadas", una
 * busqueda por RUN al abrir) y un buscador embebido por folio, RUN o nombre, que busca solo al enviarse. Resultados
 * solo REQ, con sus Casos y estados; el valor es el folio del REQ elegido. Debajo, el folio exacto de 0.9.1 (decision A
 * del responsable: Distribucion no lee REQ y vincula por folio exacto): se usa uno u otro, nunca ambos.
 */
export function LinkPicker({com, value, onChange, disabled}: {com: Row; value: string; onChange: (folio: string | undefined) => void; disabled: boolean}) {
  const runs = comRuns(com), comId = number(com, 'id');
  const [suggested, setSuggested] = useState<ReqOption[] | null>(runs.length ? null : []), [suggestError, setSuggestError] = useState('');
  const [q, setQ] = useState(''), [hint, setHint] = useState(''), [busy, setBusy] = useState(false);
  const [found, setFound] = useState<{response: Row; options: ReqOption[]} | null>(null), [error, setError] = useState('');
  const [exact, setExact] = useState('');
  const runKey = runs.join('|');
  useEffect(() => {
    if (!runKey) return;
    let active = true;
    // Una busqueda por RUN (auditada como BUSQUEDA, con su huella): el RUN no sale del cuerpo del POST.
    void Promise.all(runKey.split('|').map(run => search(run, 'RUN')))
      .then(responses => {if (active) setSuggested(reqOptions(responses, comId));})
      .catch(e => {if (active) {setSuggested([]); setSuggestError((e as Error).message);}});
    return () => {active = false;};
  }, [runKey, comId]);
  async function submit() {
    const term = q.trim();
    if (!searchable(term)) {setHint(tooShort(term) || !term ? SHORT_HINT : 'Acorta la búsqueda.'); return;}
    setHint(''); setBusy(true); setError('');
    try {const response = await search(term); setFound({response, options: reqOptions([response], comId)});}
    catch (e) {setFound(null); setError((e as Error).message);}
    finally {setBusy(false);}
  }
  // Dentro del formulario del dialogo, Enter busca y no confirma el comando.
  const onKey = (e: KeyboardEvent<HTMLInputElement>) => {if (e.key === 'Enter') {e.preventDefault(); void submit();}};
  // Elegir en el selector vacia el folio escrito; escribir un folio quita la eleccion del selector.
  const apply = (choice: LinkChoice) => {setExact(choice.exact); onChange(choice.value);};
  const pick = (option: ReqOption) => apply(pickFromList(option));
  const write = (typed: string) => apply(typeExact(typed));
  const chosen = listChoice({exact, value: value || undefined});
  return <div className="link-picker">
    {runs.length > 0 && <section className="link-suggested" aria-busy={suggested === null}>
      <h3>{SUGGESTED_TITLE}</h3>
      <p className="field-help">{SUGGESTED_HELP} RUN: {runs.map(r => formatRun(...(r.split('-') as [string, string]))).join(', ')}.</p>
      {suggested === null ? <p className="muted" role="status">Buscando gestiones relacionadas…</p>
        : suggestError ? <Callout tone="warn">{suggestError}</Callout>
        : suggested.length ? <ReqOptions name="link-req" options={suggested} value={chosen} onChange={pick} disabled={disabled}/>
        : <p className="muted">{NO_RESULTS}</p>}
    </section>}
    <section className="link-search">
      <h3>Buscar el REQ</h3>
      <div className="link-search-row">
        <label className="input-icon">
          <span className="sr-only">Folio, RUN o nombre</span>
          <Icon name="search" size={18}/>
          <input type="search" autoComplete="off" maxLength={160} placeholder="Folio, RUN o nombre" value={q} disabled={disabled}
            onChange={e => {setQ(e.target.value); setHint('');}} onKeyDown={onKey}/>
        </label>
        <button type="button" className="sm" disabled={disabled || busy} onClick={() => void submit()}>Buscar</button>
      </div>
      {hint && <p className="field-help" role="status">{hint}</p>}
      {error && <Callout tone="warn">{error}</Callout>}
      {busy && <p className="muted" role="status">Buscando…</p>}
      {found && !busy && <>
        <p className="field-help" role="status">{interpretation(found.response)}.</p>
        {list(found.response, 'readings').filter(r => r.too_many === true).map(r => <Callout key={text(r, 'type')} tone="warn">{text(r, 'message')}</Callout>)}
        {found.options.length ? <ReqOptions name="link-req" options={found.options} value={chosen} onChange={pick} disabled={disabled}/> : <p className="muted">{NO_SEARCH_RESULTS}</p>}
      </>}
    </section>
    <section className="link-exact">
      <LabeledField label={EXACT_LABEL} help={EXACT_HELP}>
        <input type="text" autoComplete="off" maxLength={FOLIO_MAX} value={exact} disabled={disabled} onChange={e => write(e.target.value)}
          onKeyDown={e => {if (e.key === 'Enter') e.preventDefault();}}/>
      </LabeledField>
    </section>
    {value && <p className="link-picked" role="status"><Icon name="link" size={16}/>{pickedFolio(exact)}: <span className="folio">{value}</span></p>}
  </div>;
}
