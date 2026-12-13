/**
 * Unidades administrables (1.0.0, D102): logica pura de la seccion Unidades de la pestana Estructura, sin React;
 * cubierta por tests/units.test.ts. El servidor decide cada orden (UNIT_CREATE, UNIT_UPDATE, SCOPE_CREATE): aqui se
 * agrupan los ambitos por unidad, se describe quien recibe y se arman los dialogos. Un ambito del nivel central se crea
 * sin campo de sede (el servidor usa CENTRAL) y una sede regional, en la unidad REG.
 */
import type {Action, Field} from '../../components/ActionDialog';

export type UnitRow = {code: string; name: string; receives: boolean; revision: number};
export type UnitScope = {id: number; code: string; name: string; area: string; state: string; regional: boolean; root: boolean};
/** Unidad con sus ambitos (raiz central primero, luego areas y sedes por codigo) y su raiz central habilitada. */
export type UnitView = UnitRow & {scopes: UnitScope[]; root: UnitScope | null};
type Raw = Record<string, unknown>;
type Region = {code: string; name: string};

/** Codigo de unidad (como Units.CODE del servidor) y los reservados: REG (sedes) y los prefijos de folio. */
export const UNIT_CODE = /^[A-Z][A-Z0-9]{1,11}$/;
export const RESERVED_UNITS = ['REG', 'COM', 'SOL', 'REQ', 'CAS'];
/** Unidad de las sedes regionales: reciben por si mismas y no se crea ni cambia su recepcion. */
export const SITES_UNIT = 'REG';

/** Motivo por el que un codigo nuevo no sirve (en lenguaje llano), o null. El servidor vuelve a validarlo. */
export function unitCodeProblem(raw: string): string | null {
  const code = raw.trim().toUpperCase();
  if (RESERVED_UNITS.includes(code)) return 'Ese código está reservado (REG, COM, SOL, REQ y CAS).';
  if (!UNIT_CODE.test(code)) return 'Usa una mayúscula inicial y de 2 a 12 mayúsculas o dígitos, sin espacios ni guiones.';
  return null;
}

const scopeOf = (s: Raw): UnitScope => {
  const regional = s.regional === true || s.level === 'REGIONAL', area = String(s.area_code ?? '');
  return {id: Number(s.id), code: String(s.code ?? ''), name: String(s.name ?? ''), area, state: String(s.state ?? 'ACTIVA'), regional,
    root: !regional && area === '' && String(s.site_code ?? 'CENTRAL') === 'CENTRAL'};
};

/** Unidades en orden de codigo, cada una con sus ambitos; los ambitos sin unidad conocida no se muestran. */
export function unitsOf(units: Raw[], scopes: Raw[]): UnitView[] {
  return units.map(u => ({code: String(u.code ?? ''), name: String(u.name ?? ''), receives: u.receives === true, revision: Number(u.revision ?? 0)}))
    .sort((a, b) => a.code.localeCompare(b.code))
    .map(u => {
      const own = scopes.filter(s => String(s.unit_code ?? '') === u.code).map(scopeOf)
        .sort((a, b) => Number(b.root) - Number(a.root) || a.code.localeCompare(b.code));
      return {...u, scopes: own, root: own.find(s => s.root && s.state === 'ACTIVA') ?? null};
    });
}

/** Quien recibe lo enviado a la unidad (misma regla que Access.receiverOf), en texto. */
export function receptionText(u: UnitView): string {
  if (u.code === SITES_UNIT) return 'Cada sede activa recibe por sí misma.';
  if (!u.receives) return 'No recibe SOL, peticiones ni entregas.';
  return u.root ? 'Recibe su Dirección (' + u.root.code + ').' : 'Recibe, pero le falta su raíz central habilitada: crea su ámbito raíz.';
}

/** Dato que la orden envia sin mostrar un control (por ejemplo, el codigo inmutable de la unidad). */
const fixed = (key: string, value: unknown, text: string): Field => ({key, label: text, type: 'custom', initial: value, render: () => null});

/** Dialogos de TI sobre unidades y ambitos, con el campo de fundamento de la pantalla. */
export function unitOrders(reason: Field) {
  return {
    create: (): Action => ({title: 'Crear unidad', type: 'UNIT_CREATE', id: null, revision: null, fields: [
      {key: 'code', label: 'Código', required: true, max: 12, help: 'Mayúscula inicial y de 2 a 12 mayúsculas o dígitos. Es único y no cambia después.',
        validate: value => unitCodeProblem(String(value ?? ''))},
      {key: 'name', label: 'Nombre de la unidad', required: true, max: 160},
      {key: 'receives', label: 'Su Dirección recibe SOL, peticiones entre unidades y entregas', type: 'checkbox'},
      reason,
    ], note: 'Las unidades no se borran. Para que reciba, crea después su ámbito raíz (la Dirección) en el nivel central.'}),
    edit: (u: UnitView): Action => ({title: 'Unidad ' + u.code, type: 'UNIT_UPDATE', id: null, revision: u.revision, fields: [
      fixed('code', u.code, 'Código'),
      {key: 'name', label: 'Nombre de la unidad', required: true, max: 160, value: u.name},
      ...(u.code === SITES_UNIT ? [fixed('receives', u.receives, 'Recepción')]
        : [{key: 'receives', label: 'Su Dirección recibe SOL, peticiones entre unidades y entregas', type: 'checkbox' as const, value: u.receives}]),
      reason,
    ], note: 'El código no cambia. ' + (u.code === SITES_UNIT ? 'Las sedes reciben por sí mismas: solo cambia el nombre.'
      : 'Desactivar la recepción se rechaza mientras queden SOL, peticiones entre unidades o entregas pendientes hacia la unidad.')}),
    /** Ambito del nivel central: sin campo de sede (el servidor usa CENTRAL); sin area es la raiz, una sola habilitada por unidad. */
    central: (units: UnitView[], unit?: string): Action => ({title: 'Crear ámbito del nivel central', type: 'SCOPE_CREATE', id: null, revision: null, fields: [
      {key: 'unit_code', label: 'Unidad', type: 'select', required: true, value: unit,
        options: units.filter(u => u.code !== SITES_UNIT).map(u => ({value: u.code, label: u.code + ' · ' + u.name}))},
      {key: 'code', label: 'Código del ámbito', required: true, max: 48, help: 'Por ejemplo, el código de la unidad para su raíz o UNIDAD-AREA para un área.'},
      {key: 'name', label: 'Nombre del ámbito', required: true, max: 160},
      {key: 'area_code', label: 'Área (opcional)', max: 48, help: 'Vacía: es la raíz de la unidad (su Dirección). Cada unidad tiene una sola raíz habilitada.'},
      reason,
    ], note: 'Queda activo en el nivel central. Si la unidad recibe, lo enviado a ella llega a su Dirección (la raíz).'}),
    /** Sede regional: unidad REG, sede y region; ACTIVA o PROYECTADA. */
    site: (regions: Region[]): Action => ({title: 'Crear sede regional', type: 'SCOPE_CREATE', id: null, revision: null, fields: [
      fixed('unit_code', SITES_UNIT, 'Unidad'), fixed('regional', true, 'Sede regional'),
      {key: 'code', label: 'Código de la sede', required: true, max: 48, help: 'Por ejemplo, REG-AR.'},
      {key: 'name', label: 'Nombre de la sede', required: true, max: 160},
      {key: 'site_code', label: 'Código de la sede física', required: true, max: 48, help: 'Por ejemplo, SEDE-TEMUCO.'},
      {key: 'region_code', label: 'Región', type: 'select', required: true, options: regions.map(r => ({value: r.code, label: r.name}))},
      {key: 'state', label: 'Estado inicial', type: 'select', required: true, value: 'ACTIVA', options: [{value: 'ACTIVA', label: 'Activa'}, {value: 'PROYECTADA', label: 'Proyectada'}]},
      reason,
    ], note: 'Una sede proyectada no recibe comunicaciones ni solicitudes; puedes preparar sus cuentas y funciones, que rigen al activarla.'}),
  };
}
