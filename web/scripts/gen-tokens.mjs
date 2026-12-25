// Generates src/generated/tokens.css from the shipped Compose palette, so web and Android cannot
// drift (ADR 2026-11-18 §8, DESIGN_SPEC §4). Token NAMES follow the Gisti design system; VALUES
// come from core/designsystem:
//   - theme/Color.kt       — the Material light / dark schemes (warm sand, redesign B)
//   - theme/GistiColors.kt — AI gradient, star, completion green, avatar tints
//   - theme/ChatColors.kt  — the light user-bubble fill
// Depth aliases (surface-card, bottom-chrome, …) mirror theme/Elevation.kt (`AppSurface`).
//
// Fails loudly (non-zero exit) when a colour the web needs disappears from the Kotlin sources.
import { readFileSync, writeFileSync, mkdirSync } from 'node:fs';
import { dirname, resolve } from 'node:path';
import { fileURLToPath, pathToFileURL } from 'node:url';

const here = dirname(fileURLToPath(import.meta.url));
const THEME_DIR = resolve(
  here,
  '../../core/designsystem/src/commonMain/kotlin/com/antonchuraev/homesearchchecklist/desingsystem/theme',
);
const OUT_FILE = resolve(here, '../src/generated/tokens.css');

/** Every Material role both schemes must define. A missing one is a build error, not a fallback. */
export const REQUIRED_ROLES = [
  'primary', 'onPrimary', 'primaryContainer', 'onPrimaryContainer',
  'secondary', 'onSecondary', 'secondaryContainer', 'onSecondaryContainer',
  'tertiary', 'onTertiary', 'tertiaryContainer', 'onTertiaryContainer',
  'error', 'onError', 'errorContainer', 'onErrorContainer',
  'background', 'onBackground', 'surface', 'onSurface', 'surfaceVariant', 'onSurfaceVariant',
  'surfaceContainerLowest', 'surfaceContainerLow', 'surfaceContainer', 'surfaceContainerHigh',
  'surfaceContainerHighest', 'inverseSurface', 'inverseOnSurface', 'inversePrimary',
  'outline', 'outlineVariant', 'scrim', 'surfaceBright', 'surfaceDim',
];

export const AVATAR_HUES = ['green', 'blue', 'peach', 'lilac', 'pink', 'amber', 'teal', 'slate'];

export class TokenSourceError extends Error {}

const kebab = (name) => name.replace(/([a-z0-9])([A-Z])/g, '$1-$2').toLowerCase();

/** `0xFFRRGGBB` → `#rrggbb` (alpha FF dropped; any other alpha kept as #rrggbbaa). */
export function argbToCss(argb) {
  const hex = argb.replace(/^0x/i, '').toLowerCase();
  if (hex.length !== 8) throw new TokenSourceError(`Not an ARGB literal: ${argb}`);
  const alpha = hex.slice(0, 2);
  const rgb = hex.slice(2);
  return alpha === 'ff' ? `#${rgb}` : `#${rgb}${alpha}`;
}

/** `[private] val Name = Color(0xAARRGGBB)` declarations → { Name: '#rrggbb' }. */
export function parseNamedColors(source) {
  const colors = {};
  for (const m of source.matchAll(/\bval\s+(\w+)\s*=\s*Color\((0x[0-9A-Fa-f]{8})\)/g)) {
    colors[m[1]] = argbToCss(m[2]);
  }
  return colors;
}

/** Body of `val <schemeName> = <factory>( … )` → { role: '#rrggbb' }. */
export function parseScheme(source, schemeName, namedColors) {
  const start = source.search(new RegExp(`\\bval\\s+${schemeName}\\s*=\\s*\\w+\\(`));
  if (start < 0) throw new TokenSourceError(`Color.kt: scheme ${schemeName} not found`);
  const open = source.indexOf('(', start);
  let depth = 0;
  let end = open;
  for (; end < source.length; end++) {
    if (source[end] === '(') depth++;
    else if (source[end] === ')' && --depth === 0) break;
  }
  const body = source.slice(open + 1, end);
  const roles = {};
  for (const m of body.matchAll(/(\w+)\s*=\s*([\w.]+(?:\(0x[0-9A-Fa-f]{8}\))?)/g)) {
    const [, role, ref] = m;
    roles[role] = resolveColorRef(ref, namedColors, `${schemeName}.${role}`);
  }
  for (const role of REQUIRED_ROLES) {
    if (!roles[role]) throw new TokenSourceError(`Color.kt: ${schemeName} lost the "${role}" role`);
  }
  return roles;
}

function resolveColorRef(ref, namedColors, where) {
  if (ref === 'Color.Black') return '#000000';
  if (ref === 'Color.White') return '#ffffff';
  const literal = ref.match(/^Color\((0x[0-9A-Fa-f]{8})\)$/);
  if (literal) return argbToCss(literal[1]);
  const value = namedColors[ref];
  if (!value) throw new TokenSourceError(`${where}: unknown colour reference "${ref}"`);
  return value;
}

/** `val <name>: Color … if (LocalIsDarkTheme.current) Color(0xD) else Color(0xL)` → { light, dark }. */
export function parseThemedColor(source, name) {
  const re = new RegExp(
    `val\\s+${name}\\s*:\\s*Color[\\s\\S]*?if\\s*\\(LocalIsDarkTheme\\.current\\)\\s*Color\\((0x[0-9A-Fa-f]{8})\\)\\s*else\\s*Color\\((0x[0-9A-Fa-f]{8})\\)`,
  );
  const m = source.match(re);
  if (!m) throw new TokenSourceError(`GistiColors.kt: themed colour "${name}" not found`);
  return { dark: argbToCss(m[1]), light: argbToCss(m[2]) };
}

/** `private val <name> = listOf( Color(0x…), … )` → ['#…', …]. */
export function parseColorList(source, name, expectedSize) {
  const m = source.match(new RegExp(`val\\s+${name}\\s*=\\s*listOf\\(([\\s\\S]*?)\\)\\s*\\n`));
  if (!m) throw new TokenSourceError(`GistiColors.kt: list "${name}" not found`);
  const values = [...m[1].matchAll(/Color\((0x[0-9A-Fa-f]{8})\)/g)].map((v) => argbToCss(v[1]));
  if (values.length !== expectedSize) {
    throw new TokenSourceError(`GistiColors.kt: "${name}" has ${values.length} colours, expected ${expectedSize}`);
  }
  return values;
}

function requireNamed(colors, name, file) {
  if (!colors[name]) throw new TokenSourceError(`${file}: colour "${name}" not found`);
  return colors[name];
}

/**
 * Builds { light: {token: value}, dark: {token: value} } from the three Kotlin sources.
 * Values are hex literals or `var(--other-token)` aliases.
 * @returns {{ light: Record<string, string>, dark: Record<string, string> }}
 */
export function buildThemes({ colorKt, gistiColorsKt, chatColorsKt }) {
  const named = parseNamedColors(colorKt);
  const light = parseScheme(colorKt, 'LightColorScheme', named);
  const dark = parseScheme(colorKt, 'DarkColorScheme', named);

  /** @type {{ light: Record<string, string>, dark: Record<string, string> }} */
  const themes = { light: {}, dark: {} };
  for (const role of REQUIRED_ROLES) {
    themes.light[kebab(role)] = light[role];
    themes.dark[kebab(role)] = dark[role];
  }

  const gisti = parseNamedColors(gistiColorsKt);
  const aiStart = { light: requireNamed(gisti, 'AiFromLight', 'GistiColors.kt'), dark: requireNamed(gisti, 'AiFromDark', 'GistiColors.kt') };
  const aiEnd = { light: requireNamed(gisti, 'AiToLight', 'GistiColors.kt'), dark: requireNamed(gisti, 'AiToDark', 'GistiColors.kt') };
  const themed = {
    'ai-start': aiStart,
    'ai-end': aiEnd,
    // D7 (owner 2026-11-18): a gradient BUTTON fill starts at the light primary #1565C0 so its white
    // 18px-bold label clears contrast; in dark the regular AI start already does.
    'ai-button-start': { light: light.primary, dark: aiStart.dark },
    star: parseThemedColor(gistiColorsKt, 'star'),
    'priority-indicator': parseThemedColor(gistiColorsKt, 'priorityIndicator'),
    success: parseThemedColor(gistiColorsKt, 'success'),
    'success-container': parseThemedColor(gistiColorsKt, 'successContainer'),
    'on-success-container': parseThemedColor(gistiColorsKt, 'onSuccessContainer'),
  };
  const tintsLight = parseColorList(gistiColorsKt, 'tintsLight', AVATAR_HUES.length);
  const tintsDark = parseColorList(gistiColorsKt, 'tintsDark', AVATAR_HUES.length);
  const inkLight = parseColorList(gistiColorsKt, 'tintContentLight', AVATAR_HUES.length);
  const inkDark = parseColorList(gistiColorsKt, 'tintContentDark', AVATAR_HUES.length);
  AVATAR_HUES.forEach((hue, i) => {
    themed[`avatar-tint-${hue}`] = { light: tintsLight[i], dark: tintsDark[i] };
    themed[`avatar-ink-${hue}`] = { light: inkLight[i], dark: inkDark[i] };
  });
  for (const [token, value] of Object.entries(themed)) {
    themes.light[token] = value.light;
    themes.dark[token] = value.dark;
  }
  themes.light['brand-blue'] = requireNamed(named, 'Blue500', 'Color.kt');
  themes.dark['brand-blue'] = themes.light['brand-blue'];

  // AppChatColors.userBubble(): light has its own blue, dark = primaryContainer.
  const chat = parseNamedColors(chatColorsKt);
  themes.light['user-bubble'] = requireNamed(chat, 'UserBubbleLight', 'ChatColors.kt');
  themes.dark['user-bubble'] = 'var(--primary-container)';
  themes.light['on-user-bubble'] = 'var(--on-primary-container)';
  themes.dark['on-user-bubble'] = 'var(--on-primary-container)';

  // Depth ladder — AppSurface (Elevation.kt). Re-declared per theme: a var() alias resolves where
  // it is declared, so an alias left only on :root would keep its LIGHT value in dark.
  const alias = (l, d = l) => ({ light: l, dark: d });
  const aliases = {
    'surface-ground': alias('var(--surface)'),
    'surface-recessed': alias('var(--surface-container)', 'var(--surface-container-high)'),
    'surface-card': alias('var(--surface-container-lowest)', 'var(--surface-container-low)'),
    'surface-docked': alias('var(--surface-card)'),
    'docked-seam': alias('var(--outline)', 'var(--outline-variant)'),
    'surface-floating': alias('var(--surface-container-lowest)', 'var(--surface-container-high)'),
    'surface-modal': alias('var(--surface-container-low)', 'var(--surface-container)'),
    'bottom-chrome': alias('var(--surface-container-highest)', 'var(--surface-container-low)'),
    'bottom-chrome-raised': alias('var(--surface-container-lowest)', 'var(--surface-container-high)'),
    'bottom-chrome-seam': alias('var(--outline)', 'var(--outline-variant)'),
    'nav-chrome': alias('var(--bottom-chrome)'),
    'chat-sheet': alias('var(--surface)', 'var(--surface-container-low)'),
    'chat-control-outline': alias('var(--outline)'),
    'chat-content-outline': alias('var(--outline-variant)'),
    'text-faint': alias('color-mix(in srgb, var(--on-surface-variant) 75%, transparent)'),
    'state-hover': alias(
      'color-mix(in srgb, var(--on-surface) 6%, transparent)',
      'color-mix(in srgb, var(--on-surface) 8%, transparent)',
    ),
    'state-pressed': alias(
      'color-mix(in srgb, var(--on-surface) 10%, transparent)',
      'color-mix(in srgb, var(--on-surface) 12%, transparent)',
    ),
    'state-selected': alias('var(--primary-container)'),
    'focus-ring-color': alias('var(--primary)'),
  };
  for (const [token, value] of Object.entries(aliases)) {
    themes.light[token] = value.light;
    themes.dark[token] = value.dark;
  }
  return themes;
}

function block(selector, tokens, colorScheme) {
  const lines = Object.entries(tokens).map(([k, v]) => `  --${k}: ${v};`);
  return `${selector} {\n  color-scheme: ${colorScheme};\n${lines.join('\n')}\n}\n`;
}

/** The full CSS file: light on :root, dark on .dark and on system-dark without an explicit choice. */
export function renderTokensCss(themes) {
  const names = Object.keys(themes.light);
  const mapping = names.map((n) => `  --color-${n}: var(--${n});`).join('\n');
  const darkInner = block(':root:not(.light)', themes.dark, 'dark')
    .split('\n')
    .map((l) => (l ? `  ${l}` : l))
    .join('\n');
  return [
    '/* GENERATED by web/scripts/gen-tokens.mjs from core/designsystem theme/*.kt — do not edit. */',
    '',
    block(':root', themes.light, 'light'),
    block(':root.dark', themes.dark, 'dark'),
    '/* No-JS fallback: the head script normally sets .light / .dark before first paint. */',
    `@media (prefers-color-scheme: dark) {\n${darkInner}}\n`,
    '/* Tailwind 4: `inline` so a .dark override reaches the utilities (bg-surface-card, …). */',
    `@theme inline {\n${mapping}\n}\n`,
  ].join('\n');
}

function main() {
  const read = (file) => readFileSync(resolve(THEME_DIR, file), 'utf8');
  const themes = buildThemes({
    colorKt: read('Color.kt'),
    gistiColorsKt: read('GistiColors.kt'),
    chatColorsKt: read('ChatColors.kt'),
  });
  mkdirSync(dirname(OUT_FILE), { recursive: true });
  writeFileSync(OUT_FILE, renderTokensCss(themes));
  console.log(`[gen-tokens] ${Object.keys(themes.light).length} colour tokens × 2 themes → ${OUT_FILE}`);
}

if (process.argv[1] && import.meta.url === pathToFileURL(process.argv[1]).href) {
  try {
    main();
  } catch (error) {
    console.error(`[gen-tokens] FAILED: ${error.message}`);
    process.exit(1);
  }
}
