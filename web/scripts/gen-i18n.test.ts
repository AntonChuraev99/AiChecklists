import { readFileSync } from 'node:fs';
import { resolve } from 'node:path';
import { fileURLToPath } from 'node:url';
import { describe, expect, it } from 'vitest';

const RES_DIR = resolve(fileURLToPath(new URL('.', import.meta.url)), '../../core/designsystem/src/commonMain/composeResources');
import {
  buildI18n,
  compileText,
  decodeComposeEscapes,
  decodeXmlEntities,
  mergeTables,
  parseStringsXml,
  placeholdersOf,
} from './gen-i18n.mjs';

const xml = (body: string) => `<?xml version="1.0" encoding="utf-8"?>\n<resources>\n${body}\n</resources>`;

/** Evaluates a generated module's object literal so the test calls the real generated functions. */
function evaluateLocale(source: string, name: string): Record<string, (...args: unknown[]) => string> {
  const selectPlural = (locale: string, n: number, forms: Record<string, string>) =>
    forms[new Intl.PluralRules(locale).select(n)] ?? forms.other;
  const body = source
    .replace(/^\/\/.*$/gm, '')
    .replace(/^import .*$/gm, '')
    .replace(/export type .*$/gm, '')
    .replace(new RegExp(`export const ${name}(: Partial<Messages>)? =`), 'return')
    // strip TS parameter / return annotations
    .replace(/\(([^()]*)\): string =>/g, (_, params: string) => `(${params.replace(/:\s*(number|string)/g, '')}) =>`);
  return new Function('selectPlural', body)(selectPlural);
}

describe('escaping (Compose Resources rules)', () => {
  it('decodes XML entities, including numeric ones', () => {
    expect(decodeXmlEntities('Help &amp; Feedback &lt;b&gt; &quot;x&quot; &apos;y&apos; &#8212; &#x2026;')).toBe(
      'Help & Feedback <b> "x" \'y\' — …',
    );
  });

  it('honours only \\n, \\t and \\uXXXX; a backslash-apostrophe stays visible as Compose shows it', () => {
    expect(decodeComposeEscapes('a\\nb\\tc\\u00e9')).toBe('a\nb\tcé');
    expect(decodeComposeEscapes("can\\'t")).toBe("can\\'t");
  });

  it('keeps literal apostrophes and quotes', () => {
    const { strings } = parseStringsXml(xml(`<string name="a">Don't "quote" me</string>`));
    expect(strings.get('a')).toBe(`Don't "quote" me`);
  });

  it('skips comments and reads empty and multi-line strings', () => {
    const { strings } = parseStringsXml(
      xml(`<!-- <string name="ghost">no</string> -->\n<string name="empty"/>\n<string name="multi">line one\nline two</string>`),
    );
    expect(strings.has('ghost')).toBe(false);
    expect(strings.get('empty')).toBe('');
    expect(strings.get('multi')).toBe('line one\nline two');
  });
});

describe('placeholders', () => {
  it('reads positional %N$s / %N$d and ignores %%', () => {
    expect([...placeholdersOf('%2$s of %1$d — 50%%')]).toEqual([
      [2, 's'],
      [1, 'd'],
    ]);
  });

  it('compiles %% to a single percent sign', () => {
    expect(compileText('Save %1$d%%', (i: number) => `a${i}`)).toBe('"Save " + String(a1) + "%"');
  });
});

describe('buildI18n', () => {
  const tables = {
    en: parseStringsXml(
      xml(`
        <string name="hello">Hello, %1$s!</string>
        <string name="progress">Step %1$d of %2$d</string>
        <string name="only_en">Only in English</string>
        <string name="escaped">Line\\nnext &amp; more</string>
        <plurals name="items_count">
          <item quantity="one">%1$d item</item>
          <item quantity="other">%1$d items</item>
        </plurals>
        <plurals name="in_list">
          <item quantity="one">%1$d item in %2$s</item>
          <item quantity="other">%1$d items in %2$s</item>
        </plurals>`),
    ),
    ru: parseStringsXml(
      xml(`
        <string name="hello">Привет, %1$s!</string>
        <string name="progress">%2$d шагов, это %1$d-й</string>
        <string name="escaped">Строка</string>
        <plurals name="items_count">
          <item quantity="one">%1$d пункт</item>
          <item quantity="few">%1$d пункта</item>
          <item quantity="many">%1$d пунктов</item>
          <item quantity="other">%1$d пункта</item>
        </plurals>`),
    ),
    hi: parseStringsXml(
      xml(`
        <string name="hello">नमस्ते, %1$d!</string>
        <plurals name="items_count">
          <item quantity="one">%1$d आइटम</item>
          <item quantity="other">%1$d आइटम्स</item>
        </plurals>`),
    ),
  };
  const { files, report } = buildI18n(tables);
  const en = evaluateLocale(files['en.ts']!, 'en');
  const ru = evaluateLocale(files['ru.ts']!, 'ru');
  const hi = evaluateLocale(files['hi.ts']!, 'hi');

  it('types positional args from EN: %s → string, %d → number', () => {
    expect(files['en.ts']).toContain('hello: (a1: string): string =>');
    expect(files['en.ts']).toContain('progress: (a1: number, a2: number): string =>');
    expect(files['en.ts']).toContain('export type Messages = typeof en;');
  });

  it('formats positional args, including reordered ones in a translation', () => {
    expect(en.hello!('Sam')).toBe('Hello, Sam!');
    expect(en.progress!(2, 5)).toBe('Step 2 of 5');
    expect(ru.progress!(2, 5)).toBe('5 шагов, это 2-й');
  });

  it('decodes escapes into the generated text', () => {
    expect(en.escaped!()).toBe('Line\nnext & more');
  });

  it('selects plural forms per locale (ru one/few/many/other, hi one/other)', () => {
    expect(en.items_count!(1)).toBe('1 item');
    expect(en.items_count!(5)).toBe('5 items');
    expect(ru.items_count!(1)).toBe('1 пункт');
    expect(ru.items_count!(3)).toBe('3 пункта');
    expect(ru.items_count!(5)).toBe('5 пунктов');
    expect(ru.items_count!(21)).toBe('21 пункт');
    expect(ru.items_count!(1.5)).toBe('1.5 пункта');
    expect(hi.items_count!(0)).toBe('0 आइटम');
    expect(hi.items_count!(2)).toBe('2 आइटम्स');
  });

  it('gives a plural with extra args the (quantity, a1, a2) signature', () => {
    expect(files['en.ts']).toContain('in_list: (quantity: number, a1: number, a2: string): string =>');
    expect(en.in_list!(3, 3, 'Groceries')).toBe('3 items in Groceries');
  });

  it('drops a translation whose placeholders do not fit the EN signature, so EN is used', () => {
    expect(hi.hello).toBeUndefined();
    expect(report.hi.dropped).toEqual(['hello']);
  });

  it('leaves missing keys out of the locale, and index.ts merges them over EN', () => {
    expect(ru.only_en).toBeUndefined();
    // EN has 6 keys (4 strings + 2 plurals), RU translates 4 of them.
    expect(report.ru.missingFallsBackToEn).toBe(2);
    expect(files['index.ts']).toContain("return { ...en, ...(await import('./ru')).ru };");
  });

  it('rejects a key that is not a valid identifier', () => {
    expect(() => buildI18n({ en: parseStringsXml(xml('<string name="bad-key">x</string>')) })).toThrow(/identifier/);
  });
});

describe('web copy on disk (strings_web.xml)', () => {
  const read = (dir: string, file: string) => parseStringsXml(readFileSync(resolve(RES_DIR, dir, file), 'utf8'));
  const shape = (text: string) => [...placeholdersOf(text)].sort(([a], [b]) => a - b);
  const en = read('values', 'strings_web.xml');

  it.each(['values-ru', 'values-hi'])('%s has the same keys and placeholders as EN', (dir) => {
    const translated = read(dir, 'strings_web.xml');
    expect([...translated.strings.keys()].sort()).toEqual([...en.strings.keys()].sort());
    expect([...translated.plurals.keys()].sort()).toEqual([...en.plurals.keys()].sort());
    for (const [key, text] of en.strings) {
      expect(shape(translated.strings.get(key)!), key).toEqual(shape(text));
    }
  });

  // The web_* keys kept in the app table are web-only too, so they follow the same rule.
  it.each(['values-ru', 'values-hi'])('%s translates every web_* key of strings.xml', (dir) => {
    const webKeys = (folder: string) => [...read(folder, 'strings.xml').strings.keys()].filter((k) => k.startsWith('web_')).sort();
    expect(webKeys(dir)).toEqual(webKeys('values'));
  });
});

describe('mergeTables (strings.xml + strings_web.xml)', () => {
  const app = parseStringsXml(xml(`<string name="inbox_title">Inbox</string><plurals name="n"><item quantity="other">%1$d</item></plurals>`));
  const web = parseStringsXml(xml(`<string name="web_search">Search</string>`));

  it('merges the files of one locale into one table', () => {
    const merged = mergeTables([
      { file: 'strings.xml', table: app },
      { file: 'strings_web.xml', table: web },
    ]);
    expect([...merged.strings.keys()]).toEqual(['inbox_title', 'web_search']);
    expect([...merged.plurals.keys()]).toEqual(['n']);
  });

  it('fails on a key defined in two files, naming both', () => {
    const dup = parseStringsXml(xml(`<string name="inbox_title">Inbox again</string>`));
    expect(() =>
      mergeTables(
        [
          { file: 'strings.xml', table: app },
          { file: 'strings_web.xml', table: dup },
        ],
        'values',
      ),
    ).toThrow(/"inbox_title" is defined in both strings.xml and strings_web.xml/);
  });

  it('fails when a string in one file shares its key with a plural in the other', () => {
    const clash = parseStringsXml(xml(`<string name="n">n</string>`));
    expect(() =>
      mergeTables([
        { file: 'strings.xml', table: app },
        { file: 'strings_web.xml', table: clash },
      ]),
    ).toThrow(/"n" is defined in both/);
  });
});
