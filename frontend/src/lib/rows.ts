/** Fila JSON devuelta por la API. Los accesores toleran campos ausentes o nulos. */
export type Row = Record<string, unknown>;

export const text = (r: Row, k: string) => r[k] == null ? '' : String(r[k]);
export const number = (r: Row, k: string) => Number(r[k] ?? 0);
export const bool = (r: Row, k: string) => r[k] === true || r[k] === 1;
export const list = (r: Row, k: string): Row[] => Array.isArray(r[k]) ? r[k] as Row[] : [];
export const obj = (r: Row, k: string): Row => r[k] != null && typeof r[k] === 'object' && !Array.isArray(r[k]) ? r[k] as Row : {};
export const ids = (r: Row, k: string): number[] => Array.isArray(r[k]) ? (r[k] as unknown[]).map(Number) : [];

const ZONE = 'America/Santiago';
const PARTS = new Intl.DateTimeFormat('es-CL', {day: 'numeric', month: 'short', year: 'numeric', hour: '2-digit', minute: '2-digit', hourCycle: 'h23', timeZone: ZONE});
const partsOf = (ms: number) => Object.fromEntries(PARTS.formatToParts(new Date(ms)).map(p => [p.type, p.value]));
/** «25 dic 2026, 14:20» en hora de Chile: el mes en letras evita confundir dia y mes, y 24 horas evita «a. m.» y «p. m.». */
export function when(value: unknown) {
  if (value == null || value === '') return '-';
  const p = partsOf(Number(value));
  return `${p.day} ${p.month.replace('.', '')} ${p.year}, ${p.hour}:${p.minute}`;
}
/** Igual que when(), con «Hoy» y «Ayer» para lo reciente (listas y avisos). now se inyecta en las pruebas. */
export function whenShort(value: unknown, now = Date.now()) {
  if (value == null || value === '') return '-';
  const p = partsOf(Number(value)), t = partsOf(now), y = partsOf(now - 86400000), time = `${p.hour}:${p.minute}`;
  const same = (o: Record<string, string>) => p.day === o.day && p.month === o.month && p.year === o.year;
  return same(t) ? `Hoy, ${time}` : same(y) ? `Ayer, ${time}` : `${p.day} ${p.month.replace('.', '')}${p.year === t.year ? '' : ' ' + p.year}, ${time}`;
}

/** Valor para <input type="datetime-local"> en la zona del navegador. Un instante nulo o 0 (sin fecha registrada) queda vacio. */
export const localInput = (ms: number | null | undefined) => ms == null || ms <= 0 ? '' : new Date(ms - new Date(ms).getTimezoneOffset() * 60000).toISOString().slice(0, 16);

export function localTime(delta = 0) {
  const d = new Date(Date.now() + delta);
  return new Date(d.getTime() - d.getTimezoneOffset() * 60000).toISOString().slice(0, 16);
}
