import {useEffect} from 'react';

/** Pregunta comun antes de abandonar una pantalla; false si alguna pide quedarse. */
export const mayLeave = () => window.dispatchEvent(new Event('siger-before-navigation', {cancelable: true}));

/**
 * Proteccion de cambios sin guardar: cierre de pestana, navegacion interna (menu, paleta, salida) y enlaces. locked: hay
 * una operacion en curso o de resultado incierto, y no se puede salir sin resolverla.
 */
export function useLeaveGuard(dirty: boolean, locked = false) {
  useEffect(() => {
    if (!dirty && !locked) return;
    const warn = (e: BeforeUnloadEvent) => {e.preventDefault(); e.returnValue = '';};
    const allow = () => !locked && confirm('Hay cambios sin guardar. ¿Salir de esta pantalla y descartarlos?');
    const guard = (e: Event) => {if (!allow()) e.preventDefault();};
    const click = (e: MouseEvent) => {
      const href = (e.target as Element).closest?.('a[href]')?.getAttribute('href');
      if (href?.startsWith('#') && href !== location.hash && href !== '#contenido' && !allow()) {e.preventDefault(); e.stopPropagation();}
    };
    window.addEventListener('beforeunload', warn);
    window.addEventListener('siger-before-navigation', guard);
    document.addEventListener('click', click, true);
    return () => {
      window.removeEventListener('beforeunload', warn);
      window.removeEventListener('siger-before-navigation', guard);
      document.removeEventListener('click', click, true);
    };
  }, [dirty, locked]);
}
