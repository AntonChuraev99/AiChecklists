import { readFileSync } from 'node:fs';
import { dirname, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';
import { describe, expect, it } from 'vitest';
import { argbToCss, buildThemes, parseScheme, renderTokensCss } from './gen-tokens.mjs';

const themeDir = resolve(
  dirname(fileURLToPath(import.meta.url)),
  '../../core/designsystem/src/commonMain/kotlin/com/antonchuraev/homesearchchecklist/desingsystem/theme',
);
const sources = {
  colorKt: readFileSync(resolve(themeDir, 'Color.kt'), 'utf8'),
  gistiColorsKt: readFileSync(resolve(themeDir, 'GistiColors.kt'), 'utf8'),
  chatColorsKt: readFileSync(resolve(themeDir, 'ChatColors.kt'), 'utf8'),
};

describe('gen-tokens', () => {
  it('converts ARGB literals', () => {
    expect(argbToCss('0xFFF4EFE7')).toBe('#f4efe7');
    expect(argbToCss('0x80000000')).toBe('#00000080');
  });

  it('reads the shipped sand palette from Color.kt (DESIGN_SPEC §0.1)', () => {
    const themes = buildThemes(sources);
    expect(themes.light.surface).toBe('#f4efe7');
    expect(themes.light['surface-container-lowest']).toBe('#fffdf9');
    expect(themes.light['outline-variant']).toBe('#e6ded1');
    expect(themes.light['on-surface']).toBe('#24211c');
    expect(themes.dark.surface).toBe('#161412');
    expect(themes.dark['surface-container-low']).toBe('#221f1b');
    expect(themes.light.primary).toBe('#1565c0');
  });

  it('maps the depth ladder per theme and the D7 gradient-button start', () => {
    const themes = buildThemes(sources);
    expect(themes.light['surface-card']).toBe('var(--surface-container-lowest)');
    expect(themes.dark['surface-card']).toBe('var(--surface-container-low)');
    expect(themes.light['nav-chrome']).toBe('var(--bottom-chrome)');
    expect(themes.light['ai-button-start']).toBe('#1565c0');
    expect(themes.light['user-bubble']).toBe('#d6e4f7');
  });

  it('defines the same token names in both themes and maps every one into @theme inline', () => {
    const themes = buildThemes(sources);
    expect(Object.keys(themes.dark).sort()).toEqual(Object.keys(themes.light).sort());
    const css = renderTokensCss(themes);
    for (const name of Object.keys(themes.light)) expect(css).toContain(`--color-${name}: var(--${name});`);
    expect(css).toContain('@theme inline {');
    expect(css).toContain(':root.dark {');
  });

  it('fails loudly when a role disappears from Color.kt', () => {
    const broken = sources.colorKt.replace(/\n\s*outlineVariant = SandOutlineVariant,/, '\n');
    expect(() => parseScheme(broken, 'LightColorScheme', {})).toThrow(/outlineVariant|unknown colour/);
    expect(() => buildThemes({ ...sources, colorKt: broken })).toThrow(/lost the "outlineVariant" role/);
  });

  it('fails loudly when an accent colour disappears from GistiColors.kt', () => {
    const broken = sources.gistiColorsKt.replace('private val AiToLight', 'private val AiToLightRenamed');
    expect(() => buildThemes({ ...sources, gistiColorsKt: broken })).toThrow(/AiToLight/);
  });
});
