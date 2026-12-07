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
