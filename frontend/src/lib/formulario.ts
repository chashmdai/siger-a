/**
 * Rotulos del Formulario Publico completo 1.0/1.1 para la ficha COM externa. Solo presentacion: los codigos y
 * valores conservados no cambian. Campos y opciones portados de CamposFormulario.ts (SMR 02d4184); fuentes, niveles,
 * roles y estados registrales segun IdentificacionCiudadana y ResultadoSrcei del Formulario (a84d2e7).
 */
import LABELS from './formulario-rotulos.json' with {type: 'json'};

// Fuente unica de los rotulos de las respuestas (0.9.9, D97): formulario-rotulos.json, que tambien lee el servidor para el
// correo a Distribucion (FormularioMail; backend/pom.xml lo copia al classpath). Aqui solo queda la logica de presentacion.
type Labels = Record<string, string>;
const FIELD_LABELS: Labels = LABELS.fields, ATTRIBUTE_LABELS: Labels = LABELS.attributes;
export const REGIONS: Labels = LABELS.regions;
const OPTIONS: Record<string, Labels> = LABELS.options;
const BOOLEAN_FIELDS: string[] = LABELS.booleans;
const lookup = (map: Labels, value: string) => Object.hasOwn(map, value) ? map[value] : value;

export function fieldLabel(key: string): string {
  if (Object.hasOwn(FIELD_LABELS, key)) return FIELD_LABELS[key];
  const group = /^grupo-nna-([1-5])-(nombre|descripcion|cantidad|edades|region|comuna)$/.exec(key);
  if (group) return `Grupo de NNA ${group[1]} · ${lookup(LABELS.groupParts, group[2])}`;
  const c = /^nna-(primary|secondary)-(method|celular|email|network|other-network|handle)$/.exec(key);
  if (c) return `${lookup(LABELS.contactSlots, c[1])} · ${lookup(LABELS.contactParts, c[2])}`;
  return key.replaceAll('-', ' ').replaceAll('_', ' ');
}
export function attributeLabel(key: string): string {
  const truncated = /^(.*)Truncada$/.exec(key);
  if (truncated) return attributeLabel(truncated[1]) + ' (fecha incompleta)';
  return Object.hasOwn(ATTRIBUTE_LABELS, key) ? ATTRIBUTE_LABELS[key] : fieldLabel(key);
}
export function fieldValue(key: string, value: string | null): string {
  if (value === null || value === '') return 'Sin dato';
  if (key === 'region' || key.endsWith('-region')) return lookup(REGIONS, value);
  if (/^nna-(primary|secondary)-method$/.test(key)) return lookup(LABELS.contactMethods, value);
  if (Object.hasOwn(OPTIONS, key)) return lookup(OPTIONS[key], value);
  if (BOOLEAN_FIELDS.includes(key)) return lookup(LABELS.yesNo, value);
  return value;
}

export const SOURCE_LABELS: Record<string, string> = {
  CLAVE_UNICA_USERINFO: 'ClaveÚnica', SRCEI: 'Registro Civil (SRCeI)', DECLARACION_CIUDADANA: 'Declaración ciudadana', SIN_DATO: 'Sin dato', MIXTA: 'Fuentes distintas por componente',
};
export const LEVEL_LABELS: Record<string, string> = {
  IDENTIDAD_AUTENTICADA: 'Identidad autenticada', CONTRASTADO_EN_FUENTE: 'Contrastado en registro; no autentica', DECLARADO_NO_CONTRASTADO: 'Declarado; no contrastado',
};
export const EXTERNAL_ROLE_LABELS: Labels = LABELS.roles;
export const INTAKE_KIND_LABELS: Record<string, string> = {
  ADULTO_CU: 'Persona adulta autenticada con ClaveÚnica', ADULTO_DECLARADO: 'Persona adulta con identificación declarada', NNA: 'Niño, niña o adolescente',
};
export const REGISTRY_LABELS: Record<string, string> = {
  NO_HABILITADO: 'Consulta registral no habilitada', COMPLETO: 'Consulta registral completa', PARCIAL: 'Consulta registral parcial', VACIO: 'Sin antecedentes registrales',
  NEGATIVA: 'Consulta registral negativa', RED: 'Consulta fallida (red)', TIMEOUT: 'Consulta fallida (tiempo de espera)', AUTORIZACION: 'Consulta sin autorización',
  INDISPONIBLE: 'Servicio registral no disponible', XML_INVALIDO: 'Respuesta registral inválida', RESPUESTA_EXCESIVA: 'Respuesta registral excesiva', SATURADO: 'Servicio registral saturado',
  RUN_DISCREPANTE: 'El RUN no coincide con el registro',
};
