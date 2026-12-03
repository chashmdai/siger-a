import {IMMEDIATE_RESULTS} from '../lib/fields';
import {labeled, RESULT_LABELS} from '../lib/labels';
import {LabeledField} from './LabeledField';
import {ChipRadios} from './Choice';
import {Callout} from './Primitives';
import {RightsEditor} from './RightsPanel';
import type {Changes} from '../lib/rightsModel.ts';
import type {Resolution} from '../lib/immediateModel.ts';
import {newRightsVars, vulnerabilityLabel, vulnerabilityNotice} from '../lib/immediateModel.ts';
import {specials, statLists} from '../features/detail/characterizationModel.ts';

/**
 * Resolucion en el acto (0.9.2, gate B05): eleccion entre dejar el registro como hoy (por defecto) o resolverlo en el
 * mismo acto, con resultado, fecha efectiva, lo resuelto y derechos y contexto del REQ que nace cerrado (mismo editor del
 * panel de derechos, RightsEditor). Las variables y el aviso de vulneracion salen del catalogo publicado por el servidor.
 */
export function ImmediateFields({catalog, value, onChange, vulnerability, offLabel, onLabel, legend = '¿Cómo termina este registro?', unavailable, disabled}: {
  catalog: unknown; value: Resolution; onChange: (v: Resolution) => void; vulnerability: boolean; offLabel: string; onLabel: string;
  legend?: string; unavailable?: string; disabled?: boolean;
}) {
  if (unavailable) return <Callout tone="neutral">{unavailable}</Callout>;
  const set = (patch: Partial<Resolution>) => onChange({...value, ...patch});
  const vars = newRightsVars(catalog);
  const notice = vulnerability ? vulnerabilityNotice(catalog, value.rights) : '';
  const label = vulnerabilityLabel(catalog);
  return <div className="immediate-fields">
    <ChipRadios legend={legend} value={value.on ? 'on' : 'off'} disabled={disabled} onChange={v => set({on: v === 'on'})}
      options={[{value: 'off', label: offLabel}, {value: 'on', label: onLabel}]}/>
    {value.on && <>
      <p className="field-help">Solo si la orientación, respuesta o remisión quedaron efectivamente concluidas, sin seguimiento pendiente. Se crea el REQ ya cerrado, sin SOL ni Caso.</p>
      <div className="form-grid">
        <LabeledField label="Resultado" required><select required disabled={disabled} value={value.result} onChange={e => set({result: e.target.value})}>
          <option value="">Seleccionar</option>
          {labeled(IMMEDIATE_RESULTS, RESULT_LABELS).map(o => <option key={o.value} value={o.value}>{o.label}</option>)}
        </select></LabeledField>
        <LabeledField label="Fecha de la gestión realizada" required><input type="datetime-local" required disabled={disabled} value={value.effective} onChange={e => set({effective: e.target.value})}/></LabeledField>
      </div>
      <LabeledField label="Qué se resolvió efectivamente" required><textarea required disabled={disabled} rows={4} maxLength={12000} value={value.reason} onChange={e => set({reason: e.target.value})}/></LabeledField>
      {vars.length > 0 && <section className="immediate-rights" aria-label="Derechos y contexto">
        <h3 className="subheading">Derechos y contexto</h3>
        {notice ? <Callout tone="warn">{notice}</Callout>
          : <p className="field-help">Opcional: marca solo lo que consta en los antecedentes.{label && ` Si el ingreso es «${label}», derechos y contexto son obligatorios.`} Después del cierre, corregirlos requiere reapertura formal.</p>}
        <RightsEditor vars={vars} lists={statLists(catalog)} special={specials(catalog)} value={value.rights} disabled={disabled}
          onChange={(v: Changes | undefined) => set({rights: v})}/>
      </section>}
    </>}
  </div>;
}
