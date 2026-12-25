import {useEffect, useRef, useState} from 'react';
import {denied} from './api';

export type Remote<T> = {data: T | null; error: string; loading: boolean};

/**
 * Consulta de una pantalla (1.0.8, D113), con una sola regla para todas: al recargar (version) se conserva lo visible hasta
 * recibir lo nuevo, sin remontar la pantalla; un fallo de red tambien lo conserva, con su error; si el servidor lo niega
 * (401, 403 o 404), se retira. Cambiar de recurso (key) empieza de cero y una respuesta atrasada no se aplica.
 */
export function useRemote<T>(key: string, version: number, load: (signal: AbortSignal) => Promise<T>, initial: T | null = null): Remote<T> {
  const [state, setState] = useState<Remote<T> & {key: string}>({key, data: initial, error: '', loading: initial === null});
  const latest = useRef(load);
  latest.current = load;
  useEffect(() => {
    const controller = new AbortController();
    setState(old => old.key === key ? {...old, loading: true} : {key, data: null, error: '', loading: true});
    latest.current(controller.signal)
      .then(data => {if (!controller.signal.aborted) setState({key, data, error: '', loading: false});})
      .catch((e: Error) => {if (!controller.signal.aborted) setState(old => ({key, data: denied(e) ? null : old.data, error: e.message, loading: false}));});
    return () => controller.abort();
  }, [key, version]);
  // Al cambiar de recurso, lo del anterior no se muestra ni un instante.
  return state.key === key ? state : {data: null, error: '', loading: true};
}
