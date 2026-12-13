/**
 * Avisos internos (0.9.4): el texto guardado de cada aviso es un marcador (lo usan el asunto del correo, MailOutbox.SUBJECTS,
 * y la marca de "ya avisado" de DistributionNotices) y no cambia. La bandeja lo presenta con ortografia completa.
 */
const PHRASES: [RegExp, string][] = [
  [/\bSe registro\b/g, 'Se registró'], [/\bTI registro\b/g, 'TI registró'], [/^Cambio el estado\b/, 'Cambió el estado'], [/^Cambio tu\b/, 'Cambió tu'],
  [/\bretiro su solicitud\b/g, 'retiró su solicitud'], [/\bSe te asigno\b/g, 'Se te asignó'], [/\bSe asigno\b/g, 'Se asignó'], [/\bresolvio\b/g, 'resolvió'],
  [/\bdevolvio\b/g, 'devolvió'], [/\bcerro\b/g, 'cerró'],
];
const WORDS: Record<string, string> = {
  clasificacion: 'clasificación', distribucion: 'distribución', ambito: 'ámbito', atencion: 'atención', asignacion: 'asignación', asuncion: 'asunción',
  autoria: 'autoría', historica: 'histórica', revision: 'revisión', termino: 'término', gestion: 'gestión', decision: 'decisión', peticion: 'petición',
  funcion: 'función', ningun: 'ningún', automaticamente: 'automáticamente', colaboracion: 'colaboración', derivacion: 'derivación', transferencia: 'transferencia',
};

export function noticeText(stored: string) {
  let out = stored;
  for (const [pattern, value] of PHRASES) out = out.replace(pattern, value);
  return out.replace(/[A-Za-z]+/g, w => {
    const fixed = WORDS[w.toLowerCase()];
    if (!fixed) return w;
    return w[0] === w[0].toUpperCase() ? fixed[0].toUpperCase() + fixed.slice(1) : fixed;
  });
}

/** Dependencias de la lectura de una notificacion (inyectadas para probarla sin red). */
export type NoticeDeps = {
  /** NOTICE_READ de la notificacion (POST /api/commands). */
  read: (id: number) => Promise<unknown>;
  /** Abre la ficha con los permisos actuales. */
  go: (kind: string, id: number) => void;
  /** Vuelve a pedir la cantidad sin leer (GET /notices/unread) para la insignia y la cifra de Inicio. */
  refresh: () => void;
  /** Recarga la bandeja (una notificacion sin ficha queda a la vista, ahora leida). */
  reload: () => void;
  detailKinds: readonly string[];
};
type NoticeRow = {id?: unknown; read_ms?: unknown; resource_type?: unknown; resource_id?: unknown};

/**
 * Abrir una notificacion (1.0.0, D105): si no estaba leida se ejecuta NOTICE_READ y despues se abre su registro con los
 * permisos actuales. Si el comando falla, igual se navega y no se la muestra como leida. Una notificacion sin ficha (por
 * ejemplo, de subrogancia) solo se marca. Devuelve true si quedo marcada en este acto.
 */
export async function openNotice(row: NoticeRow, deps: NoticeDeps): Promise<boolean> {
  let marked = false;
  if (row.read_ms == null) {
    try {await deps.read(Number(row.id)); marked = true; deps.refresh();} catch {marked = false;}
  }
  const kind = String(row.resource_type ?? '');
  if (deps.detailKinds.includes(kind)) deps.go(kind, Number(row.resource_id));
  else if (marked) deps.reload();
  return marked;
}

/**
 * «Marcar todas como leídas»: tope y cantidad desde la primera pagina de la bandeja con el filtro «Sin leer» (orden por id
 * descendente). Sin pendientes no hay orden que confirmar.
 */
export function readAllPlan(page: {total?: unknown; items?: {id: unknown}[]}): {upTo: number; total: number} | null {
  const total = Number(page.total ?? 0), first = page.items?.[0];
  return total > 0 && first ? {upTo: Number(first.id), total} : null;
}
