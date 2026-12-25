// Temas de 0.9.4 (D91): claro, oscuro, alto contraste y rosado. Cada tema es la capa semantica de tokens.css (:root)
// con las redefiniciones de themes.css; esta prueba calcula el contraste WCAG de cada par que usan los componentes, en
// los cuatro temas, y exige que ningun tema deje un token sin definir ni use un color fuera de la capa semantica.
import {test} from 'node:test';
import assert from 'node:assert/strict';
import {readFileSync} from 'node:fs';
import {fileURLToPath} from 'node:url';
import {THEME_COLOR, THEMES} from '../src/lib/themeModel.ts';

const read = (name: string) => readFileSync(fileURLToPath(new URL('../src/styles/' + name, import.meta.url)), 'utf8').replace(/\/\*[\s\S]*?\*\//g, '');
const declarations = (block: string) => {
  const out = new Map<string, string>();
  for (const m of block.matchAll(/(--[a-z0-9-]+)\s*:\s*([^;]+);/g)) out.set(m[1], m[2].trim());
  return out;
};
const rootBlock = /:root\s*\{([\s\S]*?)\n\}/.exec(read('tokens.css'))![1];
const light = declarations(rootBlock);
const themes = read('themes.css');
const themeBlock = (id: string) => new RegExp(`:root\\[data-theme="${id}"\\]\\s*\\{([\\s\\S]*?)\\n\\}`).exec(themes)?.[1];
function palette(id: string) {
  const base = new Map(light);
  if (id !== 'claro') {
    const block = themeBlock(id);
    assert.ok(block, 'bloque del tema ' + id);
    for (const [k, v] of declarations(block!)) {
      assert.ok(base.has(k), `${id}: ${k} no existe en la capa semantica de tokens.css`);
      base.set(k, v);
    }
  }
  return base;
}

const channel = (c: number) => (c /= 255) <= 0.04045 ? c / 12.92 : ((c + 0.055) / 1.055) ** 2.4;
const luminance = (hex: string) => {
  const n = parseInt(hex.slice(1), 16);
  return 0.2126 * channel((n >> 16) & 255) + 0.7152 * channel((n >> 8) & 255) + 0.0722 * channel(n & 255);
};
const contrast = (a: string, b: string) => {
  const [x, y] = [luminance(a), luminance(b)].sort((p, q) => q - p);
  return (x + 0.05) / (y + 0.05);
};

const TEXT = 4.5, MARK = 3;
const surfaces = ['--surface', '--surface-2', '--surface-3', '--bg'];
const PAIRS: [string, string, number][] = [
  ...['--ink-900', '--ink-800', '--ink-700', '--ink-600', '--ink-500'].flatMap(ink => surfaces.map(s => [ink, s, TEXT] as [string, string, number])),
  ['--link', '--surface', TEXT], ['--link', '--surface-2', TEXT], ['--primary-ink', '--primary-soft', TEXT], ['--primary-ink', '--primary-tint', TEXT],
  ['--on-primary', '--primary', TEXT], ['--on-primary', '--primary-strong', TEXT], ['--primary', '--surface', MARK], ['--focus', '--surface', MARK], ['--focus', '--bg', MARK],
  ['--field-line', '--surface', MARK], ['--field-line', '--surface-2', MARK],
  ['--rail-ink', '--rail-bg', TEXT], ['--rail-muted', '--rail-bg', TEXT], ['--rail-ink', '--rail-hover', TEXT], ['--rail-active-ink', '--rail-active-bg', TEXT],
  ['--rail-badge-ink', '--rail-badge-bg', TEXT],
  ['--decision-ink', '--decision-bg', TEXT], ['--decision-muted', '--decision-bg', TEXT], ['--decision-btn-ink', '--decision-btn-bg', TEXT], ['--decision-btn-bg', '--decision-bg', MARK],
  ['--warn-ink', '--warn-bg', TEXT], ['--ok-ink', '--ok-bg', TEXT], ['--danger-ink', '--danger-bg', TEXT], ['--info-ink', '--info-bg', TEXT],
  ['--warn-mark', '--surface', MARK], ['--ok-mark', '--surface', MARK], ['--danger-ink', '--surface', TEXT],
  ['--kind-com-ink', '--kind-com-bg', TEXT], ['--kind-sol-ink', '--kind-sol-bg', TEXT], ['--kind-req-ink', '--kind-req-bg', TEXT],
  ['--kind-cas-ink', '--kind-cas-bg', TEXT], ['--kind-flujo-ink', '--kind-flujo-bg', TEXT],
  ['--region-mark-ink', '--region-mark-bg', TEXT], ['--risk-mark-ink', '--risk-mark-bg', TEXT], ['--risk-mark-bg', '--surface', MARK],
  ...[1, 2, 3, 4, 5, 6, 7, 8].map(i => ['--chart-' + i, '--surface', MARK] as [string, string, number]),
  ['--chart-base', '--surface', MARK], ['--chart-text', '--surface', TEXT], ['--chart-muted', '--surface', TEXT],
  ...['com', 'req', 'cas', 'act', 'ok', 'warn'].flatMap(a => [['--stat-spark-' + a, '--surface', MARK], ['--stat-spark-' + a, '--stat-hero-bg', MARK]] as [string, string, number][]),
  ['--stat-ring', '--surface', MARK], ['--stat-accent-act-ink', '--stat-accent-act-bg', MARK], ['--ink-700', '--stat-segment-bg', TEXT],
  ['--ink-900', '--stat-row-hover', TEXT], ['--ink-900', '--stat-row-alt', TEXT], ['--ink-900', '--stat-hero-bg', TEXT],
  ['--ink-900', '--highlight', TEXT], ['--ink-900', '--selection', TEXT], ['--ink-700', '--warn-bg', TEXT],
];

for (const theme of THEMES) {
  test(`tema ${theme.label}: contraste de texto >= 4,5:1 y de marcas >= 3:1`, () => {
    const p = palette(theme.id);
    const failures: string[] = [];
    for (const [fore, back, min] of PAIRS) {
      const f = p.get(fore), b = p.get(back);
      assert.ok(f && /^#[0-9a-f]{6}$/i.test(f), `${theme.id}: ${fore} = ${f}`);
      assert.ok(b && /^#[0-9a-f]{6}$/i.test(b), `${theme.id}: ${back} = ${b}`);
      const c = contrast(f!, b!);
      if (c < min) failures.push(`${fore} sobre ${back} = ${c.toFixed(2)}:1 (mínimo ${min}:1)`);
    }
    assert.deepEqual(failures, [], theme.id);
  });
}

test('el alto contraste exige 7:1 en el texto principal y el emblema va sobre placa blanca en todos los temas', () => {
  const p = palette('contraste');
  for (const ink of ['--ink-900', '--ink-700', '--ink-500', '--link']) assert.ok(contrast(p.get(ink)!, p.get('--surface')!) >= 7, ink);
  for (const theme of THEMES) assert.equal(palette(theme.id).get('--plate'), '#ffffff', theme.id);
});

test('los componentes no usan colores fijos: solo tokens (salvo la placa del emblema en tokens/themes)', () => {
  for (const name of ['base.css', 'layout.css', 'components.css', 'screens.css', 'identity.css']) {
    const css = read(name);
    const hits = [...css.matchAll(/#[0-9a-fA-F]{3,8}\b|rgba?\(/g)].map(m => m[0]);
    assert.deepEqual(hits, [], name + ' tiene colores fijos');
  }
});

test('cada color de chartModel tiene su equivalente del tema en pantalla; la descarga conserva la paleta', () => {
  const model = readFileSync(fileURLToPath(new URL('../src/components/charts/chartModel.ts', import.meta.url)), 'utf8');
  const palette = JSON.parse(/CHART_COLORS = (\[[^\]]+\])/.exec(model)![1].replace(/'/g, '"')) as string[];
  const css = readFileSync(fileURLToPath(new URL('../src/styles/themes.css', import.meta.url)), 'utf8');
  palette.forEach((color, i) => {
    assert.ok(css.includes(`.stat-chart-canvas [fill="${color}"] { fill: var(--chart-${i + 1}); }`), 'relleno ' + color);
    assert.ok(css.includes(`.stat-chart-canvas [stroke="${color}"] { stroke: var(--chart-${i + 1}); }`), 'trazo ' + color);
    assert.equal(light.get('--chart-' + (i + 1)), color, 'el tema claro usa la misma paleta que se descarga');
  });
});

// BUG-UX-01 (0.9.4): el menu "Mas acciones" vive dentro de la banda de decision en el DOM; una regla descendiente de la
// banda (".decision-band ... button") le heredaba la tinta blanca y en el tema claro el menu quedaba ilegible.
test('las reglas de la banda de decision no alcanzan los botones de sus menus emergentes', () => {
  for (const name of ['components.css', 'screens.css', 'identity.css']) {
    const css = read(name);
    for (const m of css.matchAll(/([^{}]*\.decision-band[^{}]*)\{/g)) {
      for (const selector of m[1].split(',')) {
        assert.ok(!/\.decision-buttons\s+(button|a)\b/.test(selector), `${name}: selector descendiente ${selector.trim()}`);
        assert.ok(!/\.decision-band(:not\(\.idle\))?\s+(button|a)\b/.test(selector), `${name}: selector descendiente ${selector.trim()}`);
      }
    }
    assert.ok(/\.more-menu button \{[^}]*--btn-ink: var\(--ink-800\)/.test(read('components.css')), 'el menu fija su propia tinta');
  }
});

// 0.9.4 (critica final): en movil la barra debe llevar el color del carril, porque sus iconos usan la tinta clara del carril.
// Desde 1.0.8 (D113) la barra es plana en escritorio (color de la pagina) y no hay vidrio, luces ni degradados de superficie.
test('la barra superior lleva el color de la pagina en escritorio y el del carril bajo 1080 px, con su tinta', () => {
  const css = read('layout.css'), mobile = css.slice(css.indexOf('@media (max-width: 1080px)'));
  assert.ok(/\.topbar \{[^}]*background: var\(--bg\)/.test(css.slice(0, css.indexOf('@media (max-width: 1080px)'))), 'escritorio');
  assert.ok(/\.topbar \{[^}]*background: var\(--rail-bg\)/.test(mobile), 'movil');
  assert.ok(/\.topbar \.ghost \{ color: var\(--rail-ink\)/.test(mobile), 'iconos con la tinta del carril');
  for (const name of ['base.css', 'layout.css', 'components.css', 'identity.css']) assert.ok(!/backdrop-filter/.test(read(name)), name + ' sin vidrio');
});

// 1.0.8 (D113): la seccion abierta del carril se une a la pagina; si los colores difieren, la pestana queda suelta.
test('la pestana activa del carril tiene el color de la pagina (salvo alto contraste, que la marca en amarillo)', () => {
  for (const theme of THEMES) {
    const p = palette(theme.id);
    if (theme.id === 'contraste') assert.equal(p.get('--rail-active-bg'), '#ffd400');
    else assert.equal(p.get('--rail-active-bg'), p.get('--bg'), theme.id);
    assert.ok(contrast(p.get('--rail-active-bg')!, p.get('--rail-bg')!) >= (theme.id === 'oscuro' ? 1.15 : 3), theme.id + ': la pestana se distingue del carril');
  }
});

test('la figura de cada tipo de registro se distingue sobre papel y sobre la pagina', () => {
  for (const theme of THEMES) for (const kind of ['com', 'sol', 'req', 'cas', 'flujo']) for (const surface of ['--surface', '--bg'])
    assert.ok(contrast(palette(theme.id).get(`--kind-${kind}-dot`)!, palette(theme.id).get(surface)!) >= 3, `${theme.id}: ${kind} sobre ${surface}`);
});

test('la barra del navegador movil lleva el color del carril de cada tema, tambien antes de cargar', () => {
  for (const theme of THEMES) assert.equal(THEME_COLOR[theme.id], palette(theme.id).get('--rail-bg'), theme.id);
  assert.ok(readFileSync(fileURLToPath(new URL('../index.html', import.meta.url)), 'utf8').includes(`content="${THEME_COLOR.claro}"`));
});
