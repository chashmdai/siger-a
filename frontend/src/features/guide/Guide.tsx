import type {Context} from '../../app/context';
import type {MenuGroup} from '../../app/menu';
import {tasksFor} from '../../lib/tasks';
import {humanize} from '../../lib/labels';
import {Icon} from '../../components/Icon';
import {PageHeader, Panel} from '../../components/Primitives';
import {Status} from '../../components/Status';
import {QUESTIONS, STAGES, STATES} from './guideModel';

/**
 * Guia de SIGER (1.0.8, D113): como avanza un asunto, que puede hacer esta cuenta paso a paso, que significa cada estado y
 * las dudas frecuentes. Se arma con las funciones vigentes; no reemplaza la ayuda contextual de cada vista (lib/help.ts).
 */
export default function Guide({ctx, groups}: {ctx: Context; groups: MenuGroup[]}) {
  const available = new Set(groups.flatMap(g => g.items.map(i => i.path)));
  const tasks = tasksFor(ctx.user, available), records = ['com', 'sol', 'req', 'cas'].some(k => available.has(k));
  return <section className="guide">
    <PageHeader title="Guía de SIGER" lead="Lo necesario para trabajar aquí, según tus funciones. Vuelve cuando quieras desde «Guía», arriba a la derecha."/>
    {records && <Panel title="Cómo avanza un asunto" icon="flow" description="Cada expediente muestra este mismo recorrido en su encabezado, con lo que ya ocurrió y lo que falta.">
      <ol className="stages">{STAGES.map(s => <li key={s.kind} data-kind={s.kind}>
        <h3>{s.label}</h3>
        <p>{s.what}</p>
        <p className="muted">{s.who}</p>
        <p className="stage-next"><Icon name="arrowRight" size={16}/>{s.next}</p>
      </li>)}</ol>
      <p className="field-help">Una atención directa crea la Comunicación y el Requerimiento en un solo acto, sin Solicitud.</p>
    </Panel>}
    <div className="guide-columns">
      <div><Panel title="Tus tareas, paso a paso" icon="tasks" description="Solo lo que tus funciones te permiten hacer.">
        <div className="guide-tasks">{tasks.map((t, i) => <details key={t.id} open={i === 0}>
          <summary><Icon name={t.icon} size={18}/><span><strong>{t.label}</strong><small>{t.hint}</small></span><Icon name="down" size={18}/></summary>
          <ol>{t.steps.map(s => <li key={s}>{s}</li>)}</ol>
          <a className="button sm" href={'#' + t.route}>Ir ahora<Icon name="arrowRight" size={16}/></a>
        </details>)}</div>
      </Panel>
    <Panel title="Para ir más rápido" icon="sparkle">
          <ul className="shortcuts">
            <li><kbd>Ctrl</kbd> <kbd>K</kbd><span>Buscar una persona, un folio, una pantalla o una tarea desde cualquier lugar.</span></li>
            {records && <li><kbd>↑</kbd> <kbd>↓</kbd><span>Recorrer una bandeja con la vista previa abierta; <kbd>Esc</kbd> la cierra.</span></li>}
            {records && <li><Icon name="left" size={18}/> <Icon name="right" size={18}/><span>En una ficha abierta desde una bandeja, pasar a la anterior o a la siguiente sin volver.</span></li>}
            <li><Icon name="eye" size={18}/><span>Claro, oscuro, alto contraste o rosado: se cambia en tu nombre, abajo a la izquierda.</span></li>
          </ul>
        </Panel>
      </div>
      <Panel title="Dudas frecuentes" icon="message">
        <dl className="guide-questions">{QUESTIONS.filter(x => !x.needs || available.has(x.needs)).map(x => <div key={x.q}><dt>{x.q}</dt><dd>{x.a}</dd></div>)}</dl>
      </Panel>
    </div>
    {records && <Panel title="Qué significa cada estado" icon="tag">
      <div className="guide-states">{STATES.map(g => <section key={g.kind} data-kind={g.kind}>
        <h3>{g.title}</h3>
        <dl>{g.items.map(i => <div key={i.code}><dt><Status value={i.code}/><span className="sr-only">{humanize(i.code)}: </span></dt><dd>{i.text}</dd></div>)}</dl>
      </section>)}</div>
    </Panel>}
  </section>;
}
