import type {Context} from '../../app/context';
import type {Field} from '../../components/ActionDialog';
import {Callout, Panel} from '../../components/Primitives';
import {Icon} from '../../components/Icon';
import type {Row} from '../../lib/rows';
import {list, number, text, when} from '../../lib/rows';
import type {TemplateEntry} from '../../lib/closeNoticeModel';
import {TEMPLATE_LIMITS, templateEntries, templateEntryProblem, templateMessages, templateTextProblem} from '../../lib/closeNoticeModel';

/** Editor de los mensajes por tipo de gestion: un texto opcional de una linea por opcion admitida. */
function MessagesEditor({value, set, disabled}: {value: TemplateEntry[]; set: (v: TemplateEntry[]) => void; disabled: boolean}) {
  const update = (i: number, body: string) => set(value.map((e, j) => j === i ? {...e, body} : e));
  return <fieldset className="field-group" disabled={disabled}>
    <legend>Mensajes por tipo de gestión (opcionales)</legend>
    <small className="field-help">Quien cierra un REQ puede agregar al aviso el mensaje de cada gestión registrada. Deja en blanco las que no deban ofrecerse. Una línea de hasta {TEMPLATE_LIMITS.message} caracteres.</small>
    {value.length === 0 && <p className="field-help">Sin opciones: activa el listado de tipos de actuación para agregar mensajes por gestión.</p>}
    {value.map((e, i) => <label key={e.kind + ':' + e.code}>
      <span>{e.kind === 'RESULTADO' ? 'Resultado de la primera atención: ' : 'Actuación: '}{e.label}</span>
      <input maxLength={TEMPLATE_LIMITS.message} value={e.body} onChange={x => update(i, x.target.value)}/>
    </label>)}
  </fieldset>;
}

/**
 * Plantilla del aviso de cierre (0.9.2, B12; D82): solo TI. Estructura fija en texto plano: asunto, texto introductorio,
 * linea del folio, mensajes de las gestiones elegidas por quien cierra, firma y la linea de correo automatico. Cada
 * guardado crea una version nueva e inmutable que rige sin reiniciar; un aviso ya autorizado conserva su version.
 */
export function CloseNoticeTemplate({ctx, template}: {ctx: Context; template: Row}) {
  const version = number(template, 'version'), messages = list(template, 'messages');
  const edit = () => {
    const fields: Field[] = [
      {key: 'subject', label: 'Asunto', required: true, max: TEMPLATE_LIMITS.subject, value: text(template, 'subject')},
      {key: 'intro', label: 'Texto introductorio', type: 'textarea', required: true, max: TEMPLATE_LIMITS.block, value: text(template, 'intro'),
        help: 'Va antes de la línea «Folio de su presentación». No escribas el folio: SIGER lo agrega.'},
      {key: 'signature', label: 'Firma institucional', type: 'textarea', required: true, max: TEMPLATE_LIMITS.block, value: text(template, 'signature'),
        help: 'Sin datos del funcionario. Después de la firma, SIGER agrega «Este correo es automático; no lo responda.».'},
      {key: 'messages', label: 'Mensajes por tipo de gestión', type: 'custom', initial: templateEntries(template),
        render: (value, set, disabled) => <MessagesEditor value={value as TemplateEntry[]} set={set} disabled={disabled}/>,
        validate: value => templateEntryProblem(value as TemplateEntry[])},
      {key: 'texts', label: 'Textos', type: 'custom',
        validate: (_, data) => templateTextProblem('Asunto', String(data.subject ?? ''), TEMPLATE_LIMITS.subject, false)
          ?? templateTextProblem('Texto introductorio', String(data.intro ?? ''), TEMPLATE_LIMITS.block, true)
          ?? templateTextProblem('Firma institucional', String(data.signature ?? ''), TEMPLATE_LIMITS.block, true)},
    ];
    ctx.act({title: 'Guardar una nueva versión de la plantilla', type: 'NOTICE_TEMPLATE_SAVE', id: null, revision: version, fields,
      note: 'Rige desde que se guarda, sin reiniciar. Los avisos ya autorizados conservan su versión. TI no decide qué se comunica en cada expediente.',
      review: async payload => ({content: <p>Se guardará la versión {version + 1} con {templateMessages(payload.messages as TemplateEntry[]).length} mensajes por gestión.</p>,
        extra: {messages: templateMessages(payload.messages as TemplateEntry[])}})});
  };
  return <Panel title="Plantilla del aviso de cierre" icon="mail" description="Correo voluntario que la jefatura o quien atiende puede enviar al cerrar un REQ. Texto plano, sin HTML ni marcadores."
    actions={<button className="sm" onClick={edit}><Icon name="edit" size={16}/>Editar</button>}>
    <p className="timeline-meta">Versión {version} · {template.author ? 'Guardada por ' + text(template, 'author') + ' el ' + when(template.created_ms) : 'Versión inicial del sistema'}</p>
    <dl className="notice-template">
      <div><dt>Asunto</dt><dd className="notice-template-subject">{text(template, 'subject')}</dd></div>
      <div><dt>Texto introductorio</dt><dd className="preserve">{text(template, 'intro')}</dd></div>
      <div><dt>Firma</dt><dd className="preserve">{text(template, 'signature')}</dd></div>
    </dl>
    {messages.length === 0
      ? <Callout tone="neutral">Sin mensajes por gestión: el aviso lleva solo el texto institucional hasta que se carguen textos validados.</Callout>
      : <ul className="stack-list">{messages.map(m => <li key={text(m, 'kind') + ':' + text(m, 'code')}><strong>{text(m, 'label')}</strong>: {text(m, 'body')}</li>)}</ul>}
  </Panel>;
}
