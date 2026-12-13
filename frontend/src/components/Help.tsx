import {useId, useRef} from 'react';
import type {ToggleEvent} from 'react';
import {Icon} from './Icon';
import {helpOf} from '../lib/help';

/**
 * Ayuda contextual (1.0.0, D104): boton con el icono info y nombre accesible «Ayuda: <vista>» que abre un popover nativo
 * (popover="auto", como «Más acciones» y el menú de sesión). Abre con clic, toque o teclado (Intro o Espacio sobre el
 * botón) y cierra con Esc o con un clic fuera; nunca solo al pasar el mouse. No guarda estado en el navegador. Los
 * textos viven en lib/help.ts. Una clave sin texto no dibuja nada.
 */
export function Help({topic, label}: {topic: string; label?: string}) {
  const id = 'ayuda-' + useId().replace(/:/g, ''), panel = useRef<HTMLDivElement>(null), trigger = useRef<HTMLButtonElement>(null);
  const help = helpOf(topic);
  if (!help) return null;
  const name = 'Ayuda: ' + (label ?? help.title);
  // Bajo el boton al abrirse, dentro de la ventana (tambien en 390 px).
  function place(e: ToggleEvent<HTMLDivElement>) {
    if (e.newState !== 'open' || !trigger.current || !panel.current) return;
    const b = trigger.current.getBoundingClientRect(), p = panel.current;
    const width = Math.min(360, window.innerWidth - 24);
    p.style.width = width + 'px';
    p.style.left = Math.max(12, Math.min(b.left, window.innerWidth - width - 12)) + 'px';
    const below = b.bottom + 6, height = p.offsetHeight || 200;
    p.style.top = (below + height > window.innerHeight - 12 ? Math.max(12, b.top - height - 6) : below) + 'px';
  }
  return <span className="help">
    <button ref={trigger} type="button" className="ghost icon-only help-trigger" popoverTarget={id} aria-label={name} aria-haspopup="dialog">
      <Icon name="info" size={18}/>
    </button>
    <div ref={panel} id={id} popover="auto" role="dialog" aria-label={name} className="help-panel" onBeforeToggle={place}>
      <p className="help-title">{help.title}</p>
      {help.sentences.map(s => <p key={s}>{s}</p>)}
    </div>
  </span>;
}
