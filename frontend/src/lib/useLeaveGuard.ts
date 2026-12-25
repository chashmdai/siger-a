import {useEffect} from 'react';

// Salida ya autorizada (la persona acepto, o la propia aplicacion navega tras registrar): no se pregunta dos veces.
let approved = false;
/** La siguiente navegacion la inicia la aplicacion o ya fue aceptada. */
export function approveLeave() {
  approved = true;
  // Si al final no hubo cambio de ruta (por ejemplo, ya se estaba ahi), la autorizacion no queda abierta.
  setTimeout(() => {approved = false;}, 600);
}
/** Pregunta comun antes de abandonar una pantalla; false si alguna pide quedarse. */
export function mayLeave() {
  if (approved) return true;
  const allowed = window.dispatchEvent(new Event('siger-before-navigation', {cancelable: true}));
  if (allowed) approveLeave();
  return allowed;
}
/** Cambio de ruta ya ocurrido (Atras o Adelante del navegador, o un enlace): consume la autorizacion o pregunta. */
export function confirmArrival() {
  const allowed = mayLeave();
  approved = false;
  return allowed;
}

/**
 * Proteccion de cambios sin guardar: cierre de pestana, navegacion interna (menu, paleta, salida), enlaces y Atras. locked: hay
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
      if (href?.startsWith('#') && href !== location.hash && href !== '#contenido') {
        if (allow()) approveLeave(); else {e.preventDefault(); e.stopPropagation();}
      }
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
