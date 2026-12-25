import type {ReactNode} from 'react';
import {Icon} from './Icon';
import type {IconName} from './Icon';
import {Help} from './Help';

/**
 * Encabezado de pantalla: titulo, explicacion breve y acciones propias. Desde 0.9.4 no se dibuja un rotulo sobre el titulo
 * (eyebrow): el carril ya indica la seccion; la propiedad se acepta por compatibilidad y no se muestra. help: clave de
 * lib/help.ts para la ayuda contextual de la vista (1.0.0, D104).
 */
export function PageHeader({title, lead, aside, help}: {eyebrow?: ReactNode; title: ReactNode; lead?: ReactNode; aside?: ReactNode; help?: string}) {
  return <header className="page-header">
    <div className="page-header-text">
      {help ? <div className="title-row"><h1>{title}</h1><Help topic={help}/></div> : <h1>{title}</h1>}
      {lead && <p className="lead">{lead}</p>}
    </div>
    {aside && <div className="page-header-aside">{aside}</div>}
  </header>;
}

/** Bloque con titulo; "flush" deja el contenido a ras (listas y tablas). */
export function Panel({title, icon, count, description, actions, children, className = '', flush, id, help}: {
  title?: ReactNode; icon?: IconName; count?: number; description?: ReactNode; actions?: ReactNode; children?: ReactNode; className?: string; flush?: boolean; id?: string;
  /** Ayuda contextual de la seccion (lib/help.ts), solo donde sus efectos no son evidentes (D104). */
  help?: string;
}) {
  return <section className={'panel ' + (flush ? 'flush ' : '') + className} id={id}>
    {(title || actions) && <div className="panel-head">
      <div>
        {title && (help ? <div className="title-row"><h2>{icon && <Icon name={icon}/>}{title}{count != null && <span className="panel-count">{count}</span>}</h2><Help topic={help}/></div>
          : <h2>{icon && <Icon name={icon}/>}{title}{count != null && <span className="panel-count">{count}</span>}</h2>)}
        {description && <p>{description}</p>}
      </div>
      {actions && <div className="actions panel-actions">{actions}</div>}
    </div>}
    {children}
  </section>;
}

const CALLOUT_ICONS: Record<string, IconName> = {info: 'info', warn: 'alert', ok: 'checkCircle', neutral: 'info'};

/** Orientacion contextual. "warn" para condiciones que bloquean o requieren atencion. */
export function Callout({tone = 'info', title, children, role}: {tone?: 'info' | 'warn' | 'ok' | 'neutral'; title?: ReactNode; children?: ReactNode; role?: 'status' | 'alert'}) {
  return <div className={'callout ' + tone} role={role}>
    <Icon name={CALLOUT_ICONS[tone]}/>
    <div>{title && <p><strong>{title}</strong></p>}{children}</div>
  </div>;
}

/** Error visible. retry: vuelve a pedir lo que fallo, sin recargar la pagina ni perder lo demas. */
export function ErrorMessage({children, retry}: {children: ReactNode; retry?: () => void}) {
  if (retry) return <div role="alert" className="error"><Icon name="alert"/><span>{children}</span><button type="button" className="sm" onClick={retry}><Icon name="refresh" size={16}/>Reintentar</button></div>;
  return <p role="alert" className="error"><Icon name="alert"/><span>{children}</span></p>;
}

/** Estado vacio con una explicacion de por que no hay datos y, si corresponde, que hacer. */
export function EmptyState({icon = 'inbox', title, children, actions, compact}: {icon?: IconName; title: ReactNode; children?: ReactNode; actions?: ReactNode; compact?: boolean}) {
  return <div className={'empty-state' + (compact ? ' compact' : '')}>
    <span className="empty-icon"><Icon name={icon} size={compact ? 20 : 24}/></span>
    <div className="empty-text">
      <strong>{title}</strong>
      {children && <p>{children}</p>}
      {actions && <div className="actions">{actions}</div>}
    </div>
  </div>;
}

export function Skeleton({lines = 3, title}: {lines?: number; title?: boolean}) {
  return <div aria-hidden="true">
    {title && <span className="skeleton title"/>}
    {Array.from({length: lines}, (_, i) => <span key={i} className="skeleton line" style={{width: `${92 - (i * 17) % 40}%`}}/>)}
  </div>;
}

/** Datos clave en pares etiqueta/valor. Un valor vacio se muestra como "Sin informar". */
export function Facts({items, stacked}: {items: [label: string, value: ReactNode, wide?: boolean][]; stacked?: boolean}) {
  return <dl className={'facts' + (stacked ? ' stacked' : '')}>
    {items.map(([label, value, wide]) => {
      const empty = value == null || value === '' || value === '-';
      return <div key={label} className={wide ? 'wide' : undefined}><dt>{label}</dt><dd className={empty ? 'empty' : undefined}>{empty ? 'Sin informar' : value}</dd></div>;
    })}
  </dl>;
}

/** Texto de un boton mientras la operacion esta en curso. */
export function Busy({busy, label, idle}: {busy: boolean; label: string; idle: ReactNode}) {
  return busy ? <><span className="spinner" aria-hidden="true"/>{label}</> : <>{idle}</>;
}
