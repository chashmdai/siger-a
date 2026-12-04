// Datos sinteticos del gate B11 (0.9.2): el /api/catalog de stats-fixture.mjs con las dimensiones de la consulta rapida
// (las del REQ que ya publica StatEngine.catalog() y las cuatro del Caso, solo con CASOS), con los mismos codigos y forma.
import {CATALOG, STATS} from './stats-fixture.mjs';

const dim = (code, label, type, extra = {}) => ({code, label, type, cardinality: 'UNICA', catalog: null, filterable: true, measures: null, options: [], ...extra});
const options = (...pairs) => pairs.map(([code, label]) => ({code, label}));
const MATTERS = options(['UPR', 'UPR'], ['UPD', 'UPD'], ['UEP', 'UEP'], ['OTRA', 'Otra']);
export const B11_DIMENSIONS = [
  dim('PERIODO_CUENTA_PUBLICA', 'Julio a junio', 'PERIODO', {filterable: false}),
  dim('ESTADO_REQ', 'Estado del requerimiento', 'LISTA', {options: options(['ABIERTO', 'Abierto'], ['CERRADO', 'Cerrado'])}),
  dim('SEDE_VIGENTE', 'Ámbito responsable', 'AMBITO'),
  dim('UNIDAD', 'Unidad', 'UNIDAD'),
  dim('MATERIA', 'Materia', 'LISTA', {options: MATTERS}),
  dim('CASO_MATERIA', 'Materia del Caso', 'LISTA', {measures: ['CASOS'], options: MATTERS}),
  dim('CASO_ESTADO', 'Estado del Caso', 'LISTA', {measures: ['CASOS'],
    options: options(['EN_GESTION', 'En gestión'], ['EN_ESPERA', 'En espera'], ['EN_REVISION', 'En revisión'], ['CERRADO', 'Cerrado'])}),
  dim('CASO_UNIDAD', 'Unidad del Caso', 'UNIDAD', {measures: ['CASOS']}),
  dim('CASO_SEDE', 'Ámbito del Caso', 'AMBITO', {measures: ['CASOS']}),
];
export const B11_CATALOG = {...CATALOG, stats: {...STATS, dimensions: [...STATS.dimensions, ...B11_DIMENSIONS]}};
