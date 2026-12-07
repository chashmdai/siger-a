import {useId} from 'react';
import {THEMES} from '../lib/themeModel';
import {setTheme, useTheme} from '../lib/theme';

/**
 * Selector de apariencia (0.9.4, D91): grupo de radios nativos (flechas para moverse, espacio para elegir). El cambio
 * se aplica al instante y queda como preferencia local de este navegador.
 */
export function ThemePicker({compact = false}: {compact?: boolean}) {
  const theme = useTheme(), name = useId();
  return <fieldset className={'theme-picker' + (compact ? ' compact' : '')}>
    <legend>Apariencia</legend>
    <div className="theme-options">
      {THEMES.map(t => <label key={t.id} className="theme-option">
        <input type="radio" name={name} value={t.id} checked={theme === t.id} onChange={() => setTheme(t.id)}/>
        <span className={'theme-swatch swatch-' + t.id} aria-hidden="true"><span/><span/><span/></span>
        <span className="theme-option-text"><strong>{t.label}</strong>{!compact && <small>{t.description}</small>}</span>
      </label>)}
    </div>
  </fieldset>;
}
