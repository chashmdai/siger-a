import type {Row} from '../../lib/rows';
import {list} from '../../lib/rows';
import {reason} from '../../lib/fields';
import type {Context} from '../../app/context';
import {Table} from '../../components/Table';
import {Icon} from '../../components/Icon';
import {Panel} from '../../components/Primitives';
import {SCOPE_STATE_LABELS} from '../../lib/labels';
import type {UnitView} from './unitsModel';
import {receptionText, SITES_UNIT, unitOrders, unitsOf} from './unitsModel';

/**
 * Seccion Unidades (1.0.0, D102) de la pestana Estructura: cada unidad con su recepcion y sus ambitos. TI crea unidades,
 * cambia su nombre y su recepcion y crea ambitos del nivel central; AUDITORIA la consulta sin acciones (readOnly).
 * Logica en unitsModel.ts.
 */
export function Units({ctx, units, scopes, readOnly}: {ctx: Context; units: Row[]; scopes: Row[]; readOnly?: boolean}) {
  const views = unitsOf(units, scopes), orders = unitOrders(reason);
  const scopeList = (u: UnitView) => u.scopes.length === 0 ? <span className="muted">Sin ámbitos</span>
    : u.code === SITES_UNIT ? <span>{u.scopes.length} {u.scopes.length === 1 ? 'sede' : 'sedes'}</span>
    : <ul className="unit-scopes">{u.scopes.map(s => <li key={s.id}>
      <span className="cell-strong">{s.code}</span> {s.root ? <small className="muted">raíz</small> : s.area ? <small className="muted">área {s.area}</small> : null}
      {s.state !== 'ACTIVA' && <> <span className="chip">{SCOPE_STATE_LABELS[s.state] ?? s.state}</span></>}
    </li>)}</ul>;
  return <Panel title="Unidades" icon="layers" count={views.length} help="unidades"
    description="Unidades de la institución con sus ámbitos. La recepción de una unidad rige las Solicitudes, las colaboraciones, transferencias y derivaciones, las entregas a jefatura y la jefatura principal de una Atención directa. Las unidades no se borran y su código no cambia."
    actions={!readOnly && <button className="sm" onClick={() => ctx.act(orders.create())}><Icon name="plus" size={16}/>Nueva unidad</button>}>
    <Table rows={views as unknown as Row[]} empty="No hay unidades registradas." emptyIcon="layers" columns={[
      {name: 'Unidad', render: r => <span><span className="cell-strong">{String(r.code)}</span><small className="structure-sub">{String(r.name)}</small></span>},
      {name: 'Recepción', render: r => {const u = r as unknown as UnitView; return <span>
        <span className={'chip' + (u.receives || u.code === SITES_UNIT ? ' chip-ok' : '')}>{u.code === SITES_UNIT ? 'Sedes' : u.receives ? 'Recibe' : 'No recibe'}</span>
        <small className="structure-sub">{receptionText(u)}</small></span>;}},
      {name: 'Ámbitos', render: r => scopeList(r as unknown as UnitView)},
      ...(readOnly ? [] : [{name: 'Acciones', render: (r: Row) => {const u = r as unknown as UnitView; return <div className="actions compact">
        <button className="sm" onClick={() => ctx.act(orders.edit(u))}><Icon name="edit" size={16}/>{u.code === SITES_UNIT ? 'Renombrar' : 'Nombre y recepción'}</button>
        {u.code !== SITES_UNIT && <button className="sm" onClick={() => ctx.act(orders.central(views, u.code))}><Icon name="plus" size={16}/>Ámbito</button>}
      </div>;}}]),
    ]}/>
  </Panel>;
}

/** Ambitos de administration.structure o, para AUDITORIA (sin estructura), los del catalogo. */
export const unitScopes = (structure: Row[], catalog: Row) => structure.length ? structure : list(catalog, 'scopes');
