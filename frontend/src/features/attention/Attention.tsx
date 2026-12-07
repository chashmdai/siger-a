import {useEffect, useRef, useState} from 'react';
import type {FormEvent} from 'react';
import {command, request} from '../../lib/api';
import type {Result} from '../../lib/api';
import type {Row} from '../../lib/rows';
import {bool, list, localTime, number, obj, text, when} from '../../lib/rows';
import {registersAt} from '../../lib/access';
import {nameOf, scopeOf, scopes} from '../../lib/catalog';
import {CHANNELS} from '../../lib/fields';
import {CHANNEL_LABELS, labeled} from '../../lib/labels';
import type {Context} from '../../app/context';
import {Status} from '../../components/Status';
import {LabeledField} from '../../components/LabeledField';
import {ChipRadios} from '../../components/Choice';
import {Icon} from '../../components/Icon';
import {Busy, Callout, ErrorMessage, PageHeader, Panel} from '../../components/Primitives';
import {reducedMotion} from '../../components/useExit';
import type {AttentionData, Person} from './schema';
import {STEPS} from './schema';
import {controls, FirstContact, Fold, FormSection, Listening, Outcome} from './FormSections';
import {AttentionSummary} from './AttentionSummary';
import {AttentionActions} from './AttentionActions';
import {Handoffs} from './Handoffs';
import {PreparedFiles} from './PreparedFiles';
import {OriginalUpload} from './OriginalUpload';
import {Preview} from './Preview';
import {fichaPayload, fichaProblems, prepareFicha, problemStep} from './fichaModel.ts';
import {orderedRegions} from '../../lib/person/catalog.ts';
import type {Institution} from '../../lib/person/personModel.ts';
import {changeSummaryText, statCodes, withCodeLabels} from '../../lib/person/personModel.ts';
import {StatFields} from '../../components/StatFields';
import type {StatBlock} from '../detail/characterizationModel.ts';
import {completeness, newRecordVars, specials, statLists, statPayload, statProblems} from '../detail/characterizationModel.ts';
import {ImmediateFields} from '../../components/ImmediateFields';
import type {Resolution} from '../../lib/immediateModel.ts';
import {isVulnerability, noResolution, resolutionPayload, resolutionProblems} from '../../lib/immediateModel.ts';
import {CloseNoticeForm} from '../detail/CloseNotice';
import type {NoticePreview, NoticeState} from '../../lib/closeNoticeModel';
import {attentionRestriction, noNotice, noticePayload, noticeProblem, offeredForNew} from '../../lib/closeNoticeModel';
import {rightsAnchor} from '../../components/RightsPanel';
import {correctedOrigin} from '../../lib/regions';

type Pending = {type: string; id: number | null; revision: number | null; data: Row; key: string};

/** Orientacion segun el estado de continuidad calculado por el servidor. */
const NEXT_STEP: Record<string, ['info' | 'warn', string, string]> = {
  EN_ATENCION: ['info', 'Qué sigue', 'Completa la ficha a medida que obtengas datos. Si la atención quedó concluida, resuélvela; si otra persona debe continuar, entrégala.'],
  REQUIERE_CASO: ['warn', 'Requiere seguimiento', 'La ficha indica seguimiento: la jefatura principal debe abrir un Caso en este mismo REQ.'],
  PENDIENTE_RECEPCION: ['warn', 'Entrega por recibir', 'El destino debe recibirla o devolverla. Mientras tanto, la persona a cargo se mantiene y la ficha no se puede editar.'],
};

/**
 * Primera atencion progresiva. Sin row: nueva atencion (crea COM + REQ). Con row: ficha del REQ,
 * en lectura o edicion segun las facultades calculadas por el servidor (can_read / can_edit).
 */
export default function Attention({ctx, row, completed}: {ctx: Context; row?: Row; completed?: (r: Result) => void}) {
  const info = row ? obj(row, 'attention') : {};
  const isNew = !row;
  // Version guardada: se conserva intacta; el borrador en pantalla se prepara como ficha 1.2 (fichaModel.ts: prepareFicha).
  const saved = row ? obj(info, 'form') : {};
  const [form, setForm] = useState<AttentionData>(() => prepareFicha(saved));
  const [touched, setTouched] = useState<Set<string>>(() => new Set()), [attempted, setAttempted] = useState(false);
  const [editing, setEditing] = useState(isNew), [scope, setScope] = useState(String(ctx.user.home_scope)), [channel, setChannel] = useState('PRESENCIAL'), [received, setReceived] = useState(localTime());
  const [step, setStep] = useState(1), [dirty, setDirty] = useState(false), [reason, setReason] = useState(''), [error, setError] = useState(''), [busy, setBusy] = useState(false), [uncertain, setUncertain] = useState(false), [preview, setPreview] = useState<Row | null>(null);
  const [attachments, setAttachments] = useState<string[]>([]), [unprepared, setUnprepared] = useState(false), [contextOpen, setContextOpen] = useState(false);
  // Caracterizacion del ingreso (E09): opcional; solo variables con listado vigente; la atencion urgente no la exige.
  const [stat, setStat] = useState<StatBlock | undefined>(undefined);
  // Resolucion en el acto (0.9.2, B05): solo en una nueva atencion y apagada por defecto (ATTENTION_CREATE como hoy).
  // Encendida, el mismo comando lleva resolve_now con resultado, fecha, lo resuelto y derechos (Rights.inline).
  const [resolution, setResolution] = useState<Resolution>(() => noResolution(localTime()));
  // Aviso de cierre (0.9.2, D81): solo al resolver ahora, con el correo habilitado y un correo valido en la ficha.
  const [notice, setNotice] = useState<NoticeState>(noNotice), [noticePreview, setNoticePreview] = useState<NoticePreview | null>(null);
  // Clave de la operacion: se conserva tras un rechazo (409/400) y se renueva solo despues de un registro exitoso.
  const opKey = useRef(crypto.randomUUID());
  // Operacion en curso: se conserva para reintentar con la misma clave si el resultado es incierto.
  const pending = useRef<Pending | null>(null);
  const top = useRef<HTMLDivElement>(null);
  const canRead = isNew || bool(info, 'can_read'), editable = isNew || bool(info, 'can_edit');

  // Proteccion de cambios sin guardar: cierre de pestana, navegacion interna y enlaces.
  useEffect(() => {
    if (!dirty && !uncertain && !busy) return;
    const warn = (e: BeforeUnloadEvent) => {e.preventDefault(); e.returnValue = '';};
    const allow = () => !busy && !uncertain && confirm('Hay cambios sin guardar. ¿Salir de esta pantalla y descartarlos?');
    const guard = (e: Event) => {if (!allow()) e.preventDefault();};
    const click = (e: MouseEvent) => {
      const link = (e.target as Element).closest?.('a[href]');
      if (link && link.getAttribute('href')?.startsWith('#') && link.getAttribute('href') !== location.hash && link.getAttribute('href') !== '#contenido' && !allow()) {e.preventDefault(); e.stopPropagation();}
    };
    window.addEventListener('beforeunload', warn);
    window.addEventListener('siger-before-navigation', guard);
    document.addEventListener('click', click, true);
    return () => {
      window.removeEventListener('beforeunload', warn);
      window.removeEventListener('siger-before-navigation', guard);
      document.removeEventListener('click', click, true);
    };
  }, [dirty, uncertain, busy]);

  const change = (key: string, value: string) => {setForm(old => ({...old, [key]: value})); setDirty(true);};
  const setPeople = (update: (people: Person[]) => Person[]) => {setForm(old => ({...old, people: update(old.people)})); setDirty(true);};
  const setInstitutions = (update: (items: Institution[]) => Institution[]) => {setForm(old => ({...old, institutions_list: update(old.institutions_list)})); setDirty(true);};
  // Codigos vigentes de relacion y tipo de institucion (sin listado vigente, solo texto) y rotulos por version (code_labels).
  const codes = withCodeLabels(statCodes(ctx.catalog), info.code_labels);
  const problems = fichaProblems(form, saved, codes);
  const touch = (key: string) => setTouched(old => old.has(key) ? old : new Set(old).add(key));
  // Regiones en el orden que publica el servidor (catalog.regions), de norte a sur.
  const regionOrder = orderedRegions(list(ctx.catalog, 'regions'));
  const c = controls(form, change, setPeople, saved, problems, key => attempted || touched.has(key), touch, regionOrder, codes, setInstitutions);

  function goStep(n: number) {
    setStep(n);
    top.current?.scrollIntoView({behavior: reducedMotion() ? 'auto' : 'smooth', block: 'start'});
  }
  async function execute() {
    const p = pending.current;
    if (!p) return;
    setBusy(true);
    setError('');
    try {
      const result = await command(p.type, p.id, p.revision, p.data, p.key);
      pending.current = null;
      opKey.current = crypto.randomUUID();
      setUncertain(false);
      setDirty(false);
      setEditing(false);
      if (completed) completed(result);
      else {ctx.message(result.message); ctx.reload();}
    } catch (e) {
      const failure = e as Error & {status?: number};
      setError(failure.message);
      // Sin respuesta o error 5xx: no se sabe si quedo registrado; solo se permite reintentar igual.
      const ambiguous = !failure.status || failure.status >= 500;
      setUncertain(ambiguous);
      if (!ambiguous) pending.current = null;
    } finally {
      setBusy(false);
    }
  }
  function submit(e: FormEvent) {
    e.preventDefault();
    if (unprepared) {setError('Prepara el archivo seleccionado o retíralo antes de guardar.'); return;}
    if (!String(form.motive).trim()) {setError('Escribe un motivo breve. No necesitas RUN ni todos los datos personales.'); goStep(1); return;}
    const marked = Object.keys(problems);
    if (marked.length) {
      const where = Math.min(...marked.map(problemStep));
      setAttempted(true); setError(`Revisa los datos marcados en ${STEPS[where - 1].title}. Puedes dejarlos en blanco si aún no se conocen.`); goStep(where); return;
    }
    if (isNew && (!scope || !received || Number.isNaN(new Date(received).getTime()))) {setContextOpen(true); setError('Selecciona el ámbito y una fecha de recepción válida.'); goStep(1); return;}
    const resolving = isNew && resolution.on;
    const statVars = newRecordVars(ctx.catalog, channel), statIssue = isNew ? statProblems(statVars, stat, resolving ? completeness(ctx.catalog).intake : [])[0] : undefined, statBlock = isNew ? statPayload(statVars, stat) : undefined;
    if (statIssue) {setContextOpen(true); setError('Caracterización del ingreso: ' + statIssue); goStep(1); return;}
    const resolutionIssue = isNew ? resolutionProblems(ctx.catalog, resolution, received, {vulnerability: isVulnerability(ctx.catalog, statVars, stat), followup: form.course === 'SEGUIMIENTO'})[0] : undefined;
    if (resolutionIssue) {setError('Resolución: ' + resolutionIssue); goStep(3); return;}
    const noticing = resolving && offeredForNew(ctx.catalog, form.contact_email), restriction = attentionRestriction(form);
    const noticeIssue = noticing ? noticeProblem(notice, noticePreview, restriction !== '') : null;
    if (noticeIssue) {setError('Aviso de cierre: ' + noticeIssue); goStep(3); return;}
    if (!isNew && !reason.trim()) {setError('Indica el motivo de la complementación.'); return;}
    const data: Row = {form: fichaPayload(form)};
    if (isNew) Object.assign(data, {scope_id: Number(scope), channel, received_at: new Date(received).toISOString(), attachment_tokens: attachments}, statBlock ? {stat: statBlock} : {},
      resolving ? {resolve_now: true, ...resolutionPayload(ctx.catalog, resolution)} : {}, noticing ? noticePayload(notice, noticePreview, restriction !== '') : {});
    else data.reason = reason;
    pending.current = {type: isNew ? 'ATTENTION_CREATE' : 'ATTENTION_SAVE', id: row ? number(row, 'id') : null, revision: row ? number(row, 'revision') : null, data, key: opKey.current};
    void execute();
  }
  async function oldVersion(id: number) {
    try {
      const v = await request(`/attention/${number(row ?? {}, 'id')}/versions/${id}`);
      setPreview({...v, origin: info.origin, folio: row?.folio, author_name: nameOf(ctx.catalog, v.author_id)});
    } catch (e) {
      setError((e as Error).message);
    }
  }
  function cancelEditing() {
    if (!dirty || confirm('¿Descartar los cambios no guardados de esta pantalla?')) {
      setForm(prepareFicha(obj(info, 'form')));
      setDirty(false);
      setEditing(false);
      setError('');
    }
  }

  if (!canRead) return <Panel className="attention-record" title="Continuidad de tu primera atención" icon="heart" actions={<Status value={info.state}/>}>
    <p>Registraste el ingreso. La ficha complementada queda disponible solo para quienes tienen actualmente su atención o gestión a cargo.</p>
    <dl className="attention-context">
      <div><dt>Encargo actual</dt><dd>{nameOf(ctx.catalog, row?.attention_user)}</dd></div>
      <div><dt>Jefatura principal</dt><dd>{scopeOf(ctx.catalog, row?.principal_scope)}</dd></div>
    </dl>
    <Handoffs info={info} row={row!} ctx={ctx}/>
  </Panel>;

  // Contexto del ingreso (0.9.4): sus valores por omision (tu ambito, ahora, presencial) se ven en una linea y se cambian al abrirla.
  const contextSummary = [CHANNEL_LABELS[channel] ?? channel, scopeOf(ctx.catalog, Number(scope)), received ? when(new Date(received).getTime()) : 'sin fecha'].join(' · ');
  const intakeContext = isNew ? <Fold title="Contexto del ingreso" icon="inbox" hint={contextSummary.replace(/\.$/, '') + '. Cámbialo si no corresponde.'} open={contextOpen || resolution.on}>
    <FormSection title="Contexto del ingreso" icon="inbox" lead="La identidad y las facultades de quien registra provienen de su sesión; no se elige un rol para obtener permisos.">
    <div className="form-grid">
      <LabeledField label="Ámbito donde se atiende" required><select required value={scope} onChange={e => {setScope(e.target.value); setAttachments([]); setDirty(true);}}>{scopes(ctx.catalog, s => registersAt(ctx.user, number(s, 'id'))).map(o => <option key={o.value} value={o.value}>{o.label}</option>)}</select></LabeledField>
      <LabeledField label="Recepción efectiva" required><input type="datetime-local" required value={received} onChange={e => {setReceived(e.target.value); setDirty(true);}}/></LabeledField>
    </div>
    <ChipRadios legend="Canal" value={channel} options={labeled(CHANNELS, CHANNEL_LABELS)} onChange={v => {setChannel(v); setDirty(true);}}/>
    <StatFields vars={newRecordVars(ctx.catalog, channel)} lists={statLists(ctx.catalog)} special={specials(ctx.catalog)} value={stat} onChange={v => {setStat(v); setDirty(true);}}
      {...(resolution.on ? {required: completeness(ctx.catalog).intake, lead: 'Para resolver ahora, completa la caracterización pendiente (puede ser «Sin información»).'} : {})}/>
  </FormSection></Fold> : undefined;
  const locked = busy || uncertain;
  const motiveReady = String(form.motive).trim() !== '';
  const next = NEXT_STEP[text(info, 'state')];
  // D21: la region registrada se muestra solo si una version posterior la corrigio (el servidor lo decide).
  const originFix = correctedOrigin(obj(info, 'origin_region'), list(ctx.catalog, 'regions').map(r => ({code: text(r, 'code'), name: text(r, 'name')})));

  return <section className={'attention' + (isNew ? ' attention-new' : '')}>
    {isNew && <PageHeader title="Nueva atención"
      lead="Registra lo esencial ahora y completa el resto cuando esté disponible. Al guardar se crean la COM y el REQ, sin SOL ni Caso automático."/>}
    {!editing ? <section className="panel attention-record">
      <div className="attention-record-head">
        <div>
          <p className="eyebrow"><Icon name="heart" size={14}/>Primera atención</p>
          <h2>Ficha de primera atención</h2>
          <p className="muted">Una sola atención, con sus complementaciones y autoría conservadas.</p>
        </div>
        <Status value={info.state}/>
      </div>
      <dl className="attention-context">
        <div><dt>A cargo de</dt><dd>{nameOf(ctx.catalog, row?.attention_user)}</dd></div>
        <div><dt>Ámbito de atención</dt><dd>{scopeOf(ctx.catalog, row?.attention_scope)}</dd></div>
        <div><dt>Jefatura principal</dt><dd>{scopeOf(ctx.catalog, row?.principal_scope)}</dd></div>
        {originFix && <div><dt>Región de origen registrada</dt><dd>{originFix.registered}<small className="structure-sub muted">Vigente en la ficha: {originFix.current}. Los reportes usan la registrada.</small></dd></div>}
      </dl>
      {next && <Callout tone={next[0]} title={next[1]}>{next[2]}</Callout>}
      <div className="actions">
        {editable && <button className="primary" onClick={() => {setEditing(true); setStep(1);}}><Icon name="edit" size={18}/>Completar o rectificar ficha</button>}
        <button onClick={() => setPreview({form, origin: info.origin, folio: row?.folio, author_name: nameOf(ctx.catalog, info.updated_by)})}><Icon name="printer" size={18}/>Ver ficha completa o imprimir</button>
        {Object.keys(obj(row ?? {}, 'rights')).length > 0 && <button onClick={() => document.getElementById(rightsAnchor('REQ'))?.scrollIntoView({behavior: reducedMotion() ? 'auto' : 'smooth', block: 'start'})}><Icon name="shield" size={18}/>Derechos y contexto</button>}
      </div>
      <AttentionSummary form={form}/>
    </section> : <form noValidate onSubmit={submit} className="attention-editor">
      <div className="attention-layout" ref={top}>
        <nav className="stepper" aria-label="Secciones de la ficha">
          <ol>
            {STEPS.map((s, i) => <li key={s.title}>
              <button type="button" aria-current={step === i + 1 ? 'step' : undefined} onClick={() => goStep(i + 1)}>
                <span className="step-number" aria-hidden="true">{i === 0 && motiveReady ? <Icon name="check" size={16}/> : i + 1}</span>
                <span className="step-text"><strong>{s.title}</strong><small>{s.text}</small></span>
              </button>
            </li>)}
          </ol>
          <div className="stepper-note">
            <p><Icon name="user" size={16}/>Registra: <strong>{ctx.user.name}</strong></p>
            <p>Un campo vacío significa «no registrado», no una respuesta negativa.</p>
          </div>
        </nav>
        <div className="attention-panes">
          {!isNew && <Callout tone="info" title="Editando la ficha">Al guardar se crea una nueva versión con tu nombre y el motivo que indiques. La versión anterior se conserva.</Callout>}
          <fieldset disabled={locked} className="attention-fields">
            <legend className="sr-only">Registro de {ctx.user.name}</legend>
            <div className="step-pane" hidden={step !== 1}><FirstContact c={c} intake={intakeContext} errorKeys={attempted ? Object.keys(problems) : [...touched].filter(k => problems[k])}/></div>
            <div className="step-pane" hidden={step !== 2}><Listening c={c}/></div>
            <div className="step-pane" hidden={step !== 3}><Outcome c={c} resolution={isNew ? <ImmediateFields catalog={ctx.catalog} value={resolution} onChange={v => {setResolution(v); setDirty(true);}}
              vulnerability={isVulnerability(ctx.catalog, newRecordVars(ctx.catalog, channel), stat)} legend="Resolución en el acto" offLabel="Guardar y continuar después" onLabel="Resolver ahora"
              unavailable={form.course === 'SEGUIMIENTO' && !resolution.on ? 'La ficha indica seguimiento: la jefatura abre un Caso en este REQ. Para resolver en el acto, cambia la continuidad.' : undefined}/> : undefined}/>
              {isNew && resolution.on && <CloseNoticeForm base={{act: 'ATTENTION_CREATE', scope_id: scope}} result={resolution.result} enabled={ctx.catalog.citizen_mail_enabled === true}
                offered={offeredForNew(ctx.catalog, form.contact_email)} restrictions={attentionRestriction(form)} state={notice} onChange={v => {setNotice(v); setDirty(true);}} onPreview={setNoticePreview} disabled={busy}/>}</div>
            {!isNew && <section className="panel form-section">
              <LabeledField label="Motivo de esta complementación o rectificación" required help="Queda registrado junto a la nueva versión."><input required maxLength={2000} value={reason} onChange={e => {setReason(e.target.value); setDirty(true);}}/></LabeledField>
            </section>}
          </fieldset>
          {isNew && <PreparedFiles ctx={ctx} scope={Number(scope)} selected={attachments} select={v => {setAttachments(v); setDirty(true);}} disabled={locked} pendingFile={setUnprepared}/>}
          {error && <ErrorMessage>{error}</ErrorMessage>}
          {uncertain && <Callout tone="warn" title="No se conoce el resultado">Reintenta con la misma clave, sin modificar la captura. No se generará un segundo ingreso.</Callout>}
        </div>
      </div>
      <div className="save-bar" role="region" aria-label="Guardar ficha">
        <span className={'save-state' + (dirty ? ' dirty' : '')}><span className="save-dot" aria-hidden="true"/>{dirty ? 'Cambios sin guardar' : 'Sin cambios pendientes'}<small>Puedes guardar desde cualquier sección.</small></span>
        <div className="actions">
          {!isNew && <button type="button" className="ghost" disabled={locked} onClick={cancelEditing}>Cancelar edición</button>}
          <button type="button" disabled={step === 1 || locked} onClick={() => goStep(step - 1)} aria-label="Sección anterior"><Icon name="left" size={18}/><span className="hide-sm">Anterior</span></button>
          <button type="button" disabled={step === 3 || locked} onClick={() => goStep(step + 1)} aria-label="Sección siguiente"><span className="hide-sm">Siguiente</span><Icon name="right" size={18}/></button>
          {uncertain
            ? <button type="button" className="primary" disabled={busy} onClick={() => void execute()}><Busy busy={busy} label="Reintentando…" idle={<><Icon name="refresh" size={18}/>Reintentar la misma operación</>}/></button>
            : <button className="primary" disabled={busy}><Busy busy={busy} label="Guardando…" idle={<><Icon name="check" size={18}/>{isNew ? (resolution.on ? 'Registrar y resolver atención' : 'Registrar atención y crear REQ') : 'Guardar complementación'}</>}/></button>}
        </div>
      </div>
    </form>}
    {!isNew && !editing && <>
      <AttentionActions ctx={ctx} row={row} info={info}/>
      <Handoffs ctx={ctx} row={row} info={info}/>
      {bool(info, 'can_edit') && <OriginalUpload ctx={ctx} row={row}/>}
      <details className="disclosure">
        <summary><Icon name="history" size={18}/>Versiones de la ficha <small className="muted">({list(info, 'versions').length} más recientes)</small><Icon name="down" size={18}/></summary>
        <div className="disclosure-body">
          {list(info, 'versions').length === 0 ? <p className="muted">Aún no hay versiones anteriores.</p> : <ol className="timeline compact">
            {list(info, 'versions').map(v => <li key={number(v, 'id')}>
              <div className="timeline-head"><strong>{text(v, 'author')}</strong><span className="timeline-meta">{when(v.registered_ms)}</span></div>
              {text(v, 'reason') && <p className="timeline-body">{text(v, 'reason')}</p>}
              {changeSummaryText(v.change_summary) && <p className="timeline-meta">{changeSummaryText(v.change_summary)}</p>}
              <div className="timeline-actions"><button className="sm" onClick={() => void oldVersion(number(v, 'id'))}><Icon name="eye" size={16}/>Ver versión {text(v, 'requirement_revision')}</button></div>
            </li>)}
          </ol>}
        </div>
      </details>
    </>}
    {!editing && error && <ErrorMessage>{error}</ErrorMessage>}
    {preview && <Preview data={preview} codes={codes} close={() => setPreview(null)}/>}
  </section>;
}
