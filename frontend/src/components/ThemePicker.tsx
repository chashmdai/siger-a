import {useId} from 'react';
import {THEMES} from '../lib/themeModel';
import {setTheme, useTheme} from '../lib/theme';

/**
 * Selector de apariencia (0.9.4, D91): grupo de radios nativos (flechas para moverse, espacio para elegir). El cambio
 * se aplica al instante y queda como preferencia local de este navegador.
 */
export function ThemePicker({compact = false, variant}: {compact?: boolean; variant?: 'swatches'}) {
  const theme = useTheme(), name = useId();
  if (variant === 'swatches') return <fieldset className="theme-picker swatches">
    <legend>Apariencia</legend>
    <div className="theme-options">
      {THEMES.map(t => <label key={t.id} className="theme-option" title={t.label}>
        <input type="radio" name={name} value={t.id} checked={theme === t.id} onChange={e => setTheme(t.id, centerOf(e.currentTarget.closest('label')))}/>
        <span className={'theme-swatch swatch-' + t.id} aria-hidden="true"><span/><span/><span/></span>
        <span className="sr-only">{t.label}</span>
      </label>)}
    </div>
    <span className="theme-picker-current" aria-hidden="true">{THEMES.find(t => t.id === theme)?.label}</span>
  </fieldset>;
  return <fieldset className={'theme-picker' + (compact ? ' compact' : '')}>
    <legend>Apariencia</legend>
    <div className="theme-options">
      {THEMES.map(t => <label key={t.id} className="theme-option">
        <input type="radio" name={name} value={t.id} checked={theme === t.id} onChange={e => setTheme(t.id, centerOf(e.currentTarget.closest('label')))}/>
        <span className={'theme-swatch swatch-' + t.id} aria-hidden="true"><span/><span/><span/></span>
        <span className="theme-option-text"><strong>{t.label}</strong>{!compact && <small>{t.description}</small>}</span>
      </label>)}
    </div>
  </fieldset>;
}

function centerOf(el: Element | null): {x: number; y: number} | undefined {
  if (!el) return undefined;
  const r = el.getBoundingClientRect();
  return {x: r.left + r.width / 2, y: r.top + r.height / 2};
}
