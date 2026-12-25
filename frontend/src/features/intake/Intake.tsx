import {useEffect, useRef, useState} from 'react';
import type {FormEvent, ReactNode} from 'react';
import {command, discardDraft, draftDocuments, stageIntakeDocument} from '../../lib/api';
import type {Result} from '../../lib/api';
import type {Row} from '../../lib/rows';
import {localTime, number, text, when} from '../../lib/rows';
import {attentionScopes, intakeScopes, resolveScope} from '../../lib/registration';
import {useLeaveGuard} from '../../lib/useLeaveGuard';
import {scopeOf, scopes} from '../../lib/catalog';
import {CHANNELS} from '../../lib/fields';
import {CHANNEL_LABELS, labeled} from '../../lib/labels';
import type {Context} from '../../app/context';
import {ChipRadios} from '../../components/Choice';
import {Icon} from '../../components/Icon';
import type {IconName} from '../../components/Icon';
import {Busy, Callout, ErrorMessage, PageHeader} from '../../components/Primitives';
import {orderedRegions} from '../../lib/person/catalog.ts';
import {list} from '../../lib/rows';
import {statCodes} from '../../lib/person/personModel.ts';
import type {IntakeControls} from './IntakeFields';
import {FactsAndInstitutions, PersonsFields, PresenterFields} from './IntakeFields';
import type {IntakeData, PresenterKind} from './intakeModel.ts';
import {comCreatePayload, emptyIntake, intakeProblems} from './intakeModel.ts';
import {StatFields} from '../../components/StatFields';
import type {StatBlock} from '../detail/characterizationModel.ts';
import {newRecordVars, specials, statLists, statPayload, statProblems} from '../detail/characterizationModel.ts';

const SECTIONS: [id: string, title: string, icon: IconName][] = [['recepcion', 'Cómo y cuándo llegó', 'inbox'], ['antecedentes', 'Qué dice', 'message'], ['requiriente', 'Quién presenta y contacto', 'user'],
  ['personas', 'Personas relacionadas', 'people'], ['documentos', 'Documentos', 'file'], ['clasificacion', 'Hechos, instituciones y clasificación', 'tag']];

function Section({n, children, lead}: {n: number; children: ReactNode; lead?: ReactNode}) {
  const [id, title, icon] = SECTIONS[n - 1];
  return <section className="panel form-section" id={'ingreso-' + id} aria-labelledby={'ingreso-' + id + '-t'}>
    <div className="panel-head"><div>
      <h2 id={'ingreso-' + id + '-t'}><span className="section-number" aria-hidden="true">{n}</span><Icon name={icon}/>{title}</h2>
      {lead && <p>{lead}</p>}
    </div></div>
    {children}
  </section>;
}

/**
 * Registro de una Comunicacion externa por clasificar: crea solo la COM, pendiente de distribucion, con su ficha de
 * ingreso (0.8.0, D33: persona canonica, hechos e instituciones; intakeModel.ts). Lo minimo sigue siendo asunto y relato.
 * La clave de operacion se conserva mientras la pantalla siga abierta, para reintentos seguros.
 */
export default function Intake({ctx, completed}: {ctx: Context; completed: (r: Result) => void}) {
  const [scopeChoice, setScope] = useState(''), [channel, setChannel] = useState('PRESENCIAL'), [received, setReceived] = useState(localTime());
  const [values, setValues] = useState<Record<string, string>>({subject: '', body: ''});
  const [intake, setIntake] = useState<IntakeData>(emptyIntake), [kind, setKind] = useState<PresenterKind>('PERSONA');
  // Caracterizacion del ingreso (E09): opcional; sin listado vigente no aparece. Lo minimo sigue siendo asunto y relato.
  const [stat, setStat] = useState<StatBlock | undefined>(undefined);
  const [touched, setTouched] = useState<Set<string>>(() => new Set()), [attempted, setAttempted] = useState(false);
  const [drafts, setDrafts] = useState<Row[]>([]), [selected, setSelected] = useState<string[]>([]);
  const [file, setFile] = useState<File | null>(null), [error, setError] = useState(''), [busy, setBusy] = useState(false), [fileEpoch, setFileEpoch] = useState(0);
  const key = useRef(crypto.randomUUID()), uploadKey = useRef(crypto.randomUUID());
  useEffect(() => {
    let live = true;
    void draftDocuments().then(d => {if (live) setDrafts(d);}).catch(e => {if (live) setError((e as Error).message);});
    return () => {live = false;};
  }, [ctx.user.id]);
  // D112: ambitos con funcion de registro vigente; la adscripcion es una preferencia, no un requisito (registration.ts).
  const eligible = intakeScopes(ctx.user, ctx.catalog), scope = resolveScope(scopeChoice, ctx.user.home_scope, eligible);
  // El primer ambito resuelto queda fijado: una recarga del catalogo no lo cambia sin aviso (si deja de ser elegible, queda por elegir).
  useEffect(() => {if (!scopeChoice && scope) setScope(scope);}, [scopeChoice, scope]);
  // Con adjuntos marcados el ambito no se cambia, salvo que el anterior haya dejado de ser elegible.
  const scopeLocked = selected.length > 0 && scope !== '';
  const allowed = scopes(ctx.catalog, s => eligible.includes(number(s, 'id')));
  const change = (field: string, value: string) => setValues(v => ({...v, [field]: value}));
  const codes = statCodes(ctx.catalog);
  const problems = intakeProblems(intake, kind, {}, codes);
  const c: IntakeControls = {data: intake, previous: emptyIntake(), update: setIntake, kind, setKind, codes, regions: orderedRegions(list(ctx.catalog, 'regions')),
    error: key => problems[key] && (attempted || touched.has(key)) ? problems[key] : undefined, touch: key => setTouched(old => old.has(key) ? old : new Set(old).add(key))};
  // Lo escrito no se pierde por un clic en el menu: se pregunta antes de salir.
  const [saved, setSaved] = useState(false), pristine = useRef(JSON.stringify(emptyIntake()));
  useLeaveGuard(!saved && (values.subject.trim() !== '' || values.body.trim() !== '' || selected.length > 0 || JSON.stringify(intake) !== pristine.current), busy);
  const clearFile = () => {setFile(null); setFileEpoch(x => x + 1);};

  async function prepare() {
    if (!file) return;
    if (!scope) {setError('Selecciona el ámbito de captura antes de preparar adjuntos.'); return;}
    setBusy(true);
    setError('');
    try {
      const d = await stageIntakeDocument(scope, uploadKey.current, file);
      setDrafts(x => [...x.filter(v => text(v, 'token') !== text(d, 'token')), {...d, scope_id: Number(scope), created_ms: Date.now()}]);
      setSelected(x => Array.from(new Set([...x, text(d, 'token')])));
      clearFile();
      uploadKey.current = crypto.randomUUID();
    } catch (e) {
      setError((e as Error).message);
    } finally {
      setBusy(false);
    }
  }
  async function remove(token: string) {
    setBusy(true);
    setError('');
    try {
      await discardDraft(token);
      setDrafts(x => x.filter(d => text(d, 'token') !== token));
      setSelected(x => x.filter(t => t !== token));
    } catch (e) {
      setError((e as Error).message);
    } finally {
      setBusy(false);
    }
  }
  async function submit(e: FormEvent) {
    e.preventDefault();
    if (file) {setError('Prepara el archivo elegido o retíralo antes de confirmar el ingreso.'); return;}
    if (!eligible.includes(Number(scope))) {setError('Selecciona el ámbito de captura.'); return;}
    if (Object.keys(problems).length) {setAttempted(true); setError('Revisa los datos marcados. Puedes dejarlos en blanco si aún no se conocen.'); return;}
    // La caracterizacion se revisa con el canal elegido al final (cambiar el canal cambia la via derivada).
    const statVars = newRecordVars(ctx.catalog, channel), statIssue = statProblems(statVars, stat, [])[0];
    if (statIssue) {setError('Caracterización del ingreso: ' + statIssue); return;}
    setBusy(true);
    setError('');
    try {
      const payload = comCreatePayload({scope, channel, received, subject: values.subject, body: values.body, attachments: selected}, intake, kind, statPayload(statVars, stat));
      const result = await command('COM_CREATE', null, null, payload, key.current);
      setSaved(true);
      completed(result);
    } catch (e) {
      setError((e as Error).message);
    } finally {
      setBusy(false);
    }
  }
  function field(name: string, label: string, max: number, required = false, type = 'text', help?: string) {
    return <label><span>{label}{required && <span className="required-mark" aria-hidden="true">*</span>}</span><input type={type} required={required} maxLength={max} value={values[name]} onChange={e => change(name, e.target.value)}/>{help && <small>{help}</small>}</label>;
  }

  // Acceso directo por #nuevo sin ambito elegible (D112): se explica en vez de mostrar un formulario que el servidor rechazaria.
  if (eligible.length === 0) return <>
    <PageHeader help="nuevo" eyebrow={<><Icon name="inbox" size={14}/>Comunicación externa</>} title="Registrar comunicación" lead="Registra lo recibido tal como llegó, pendiente de distribución."/>
    <Callout tone="info" title="Sin función de registro vigente">Registrar comunicaciones requiere una función Administrativa, Profesional, de Jefatura o de Dirección vigente en un ámbito habilitado.</Callout>
  </>;

  return <>
    <PageHeader help="nuevo" eyebrow={<><Icon name="inbox" size={14}/>Comunicación externa</>} title="Registrar comunicación"
      lead="Bastan el asunto y el relato, tal como llegaron. Queda por distribuir a la jefatura que corresponda."/>
    {attentionScopes(ctx.user, ctx.catalog).length > 0 && <Callout title="¿Estás atendiendo directamente a una persona?">Usa <a href="#atencion">Atención directa</a>: crea la Comunicación y el Requerimiento de una vez, y permite continuar la ficha.</Callout>}
    <div className="intake-layout">
      <nav className="intake-index" aria-label="Secciones del ingreso">
        <ol>{SECTIONS.map(([id, title], i) => <li key={id}><a href={'#ingreso-' + id} onClick={e => {e.preventDefault(); document.getElementById('ingreso-' + id)?.scrollIntoView({behavior: 'smooth', block: 'start'});}}><span className="section-number" aria-hidden="true">{i + 1}</span>{title}</a></li>)}</ol>
      </nav>
      <form onSubmit={submit} className="intake-form">
        <fieldset disabled={busy}>
          <Section n={1}>
            <div className="form-grid">
              <label><span>Ámbito de captura<span className="required-mark" aria-hidden="true">*</span></span><select required disabled={scopeLocked} value={scope} onChange={e => {setScope(e.target.value); setSelected([]);}}>{scope === '' && <option value="">Selecciona un ámbito</option>}{allowed.map(o => <option key={o.value} value={o.value}>{o.label}</option>)}</select>{scopeLocked && <small>Los adjuntos preparados pertenecen a este ámbito. Desmárcalos antes de cambiarlo.</small>}{selected.length > 0 && !scopeLocked && <small>El ámbito anterior ya no está disponible. Al elegir otro se desmarcan los adjuntos; los preparados se conservan.</small>}</label>
              <label><span>Fecha y hora de recepción<span className="required-mark" aria-hidden="true">*</span></span><input type="datetime-local" value={received} required onChange={e => setReceived(e.target.value)}/></label>
            </div>
            <ChipRadios legend="Canal real" value={channel} options={labeled(CHANNELS, CHANNEL_LABELS)} onChange={setChannel}/>
          </Section>
          <Section n={2}>
            {field('subject', 'Asunto', 240, true, 'text', 'Una frase que permita reconocer el ingreso en las bandejas.')}
            <label><span>Relato original y antecedentes disponibles<span className="required-mark" aria-hidden="true">*</span></span><textarea required rows={6} maxLength={20000} value={values.body} onChange={e => change('body', e.target.value)}/></label>
          </Section>
          <Section n={3} lead="Opcional. Lo que se sepa ahora; puede completarse después en la ficha.">
            <PresenterFields c={c}/>
          </Section>
          <Section n={4} lead="Opcional. No es un registro maestro de personas ni una búsqueda por RUN: conserva los antecedentes de este ingreso.">
            <PersonsFields c={c}/>
          </Section>
          <Section n={5} lead="Se preparan en almacenamiento privado y se incorporan con la COM al confirmar.">
            <div className="file-picker">
              <input type="file" key={fileEpoch} aria-label="Original, máximo 25 MiB" onChange={e => {setFile(e.target.files?.[0] ?? null); uploadKey.current = crypto.randomUUID();}}/>
              <button type="button" disabled={!file || !scope} onClick={() => void prepare()}><Icon name="upload" size={18}/>Preparar adjunto</button>
              {file && <button type="button" className="ghost" onClick={clearFile}>Retirar archivo elegido</button>}
            </div>
            {drafts.length > 0 && <>
              <h3 className="subheading">Adjuntos preparados <small className="muted">· marca los que corresponden a esta COM</small></h3>
              <ul className="draft-list">
                {drafts.map(d => <li className="draft-row" key={text(d, 'token')}>
                  <label className="check">
                    <input type="checkbox" disabled={number(d, 'scope_id') !== Number(scope)} checked={selected.includes(text(d, 'token'))} onChange={e => setSelected(x => e.target.checked ? [...x, text(d, 'token')] : x.filter(t => t !== text(d, 'token')))}/>
                    <span><Icon name="file" size={16}/> {text(d, 'name')}<small>{scopeOf(ctx.catalog, d.scope_id)} · {when(d.created_ms)}</small></span>
                  </label>
                  <button type="button" className="ghost sm" onClick={() => void remove(text(d, 'token'))}>Eliminar preparación</button>
                </li>)}
              </ul>
            </>}
            <p className="field-help">Hasta 12 adjuntos preparados por usuario. Los preparados no enviados quedan privados para recuperarlos o retirarlos; no generan una COM.</p>
          </Section>
          <Section n={6} lead="Opcional. Sirve para las estadísticas y puede completarse después en la ficha.">
            <FactsAndInstitutions c={c}/>
            <StatFields vars={newRecordVars(ctx.catalog, channel)} lists={statLists(ctx.catalog)} special={specials(ctx.catalog)} value={stat} onChange={setStat}/>
          </Section>
        </fieldset>
        {error && <ErrorMessage>{error}</ErrorMessage>}
        <div className="save-bar">
          <span className="save-state"><Icon name="file" size={16}/>{selected.length === 1 ? '1 adjunto' : `${selected.length} adjuntos`} para esta comunicación<small>Quedará por distribuir a la jefatura que corresponda.</small></span>
          <div className="actions">
            <button className="primary" disabled={busy}><Busy busy={busy} label="Conservando…" idle={<><Icon name="check" size={18}/>Registrar comunicación</>}/></button>
          </div>
        </div>
      </form>
    </div>
  </>;
}
