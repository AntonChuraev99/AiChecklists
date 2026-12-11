// Generates typed web i18n from the Compose Resources string tables (ADR 2026-11-18 §8):
//   core/designsystem/src/commonMain/composeResources/values{,-ru,-hi}/strings.xml
//   + strings_web.xml (web-only copy, same folders; optional per locale)
//   → src/generated/i18n/{en,ru,hi,index}.ts
//
// The files of one locale are merged into one table; a key defined in two files is an error (the
// Compose Resources build would reject the same duplicate).
//
// Every message becomes a typed function: `%1$s` → a `string` parameter, `%1$d` → a `number`.
// `<plurals>` select their form with Intl.PluralRules; a plural whose only placeholder is `%1$d`
// takes one `count` argument, any other plural takes `(quantity, a1, a2…)` like
// Compose's pluralStringResource(res, quantity, *args).
//
// Escaping follows Compose Resources (not AAPT): XML entities are decoded by the XML layer, then
// only `\n`, `\t` and `\uXXXX` are escapes. Apostrophes and quotes are literal; any other
// backslash stays on screen exactly as Compose shows it. `%%` renders one `%`.
//
// EN is the source of truth for keys and signatures. A RU/HI entry whose placeholders do not fit
// the EN signature is dropped (EN is shown instead) and reported; missing keys fall back to EN.
import { existsSync, readFileSync, writeFileSync, mkdirSync } from 'node:fs';
import { dirname, resolve } from 'node:path';
import { fileURLToPath, pathToFileURL } from 'node:url';

const here = dirname(fileURLToPath(import.meta.url));
const RES_DIR = resolve(here, '../../core/designsystem/src/commonMain/composeResources');
const OUT_DIR = resolve(here, '../src/generated/i18n');

export const LOCALES = [
  { code: 'en', dir: 'values' },
  { code: 'ru', dir: 'values-ru' },
  { code: 'hi', dir: 'values-hi' },
];

/** String tables read per locale folder, in order. Only `strings.xml` is required. */
export const SOURCE_FILES = ['strings.xml', 'strings_web.xml'];

export class I18nSourceError extends Error {}

/**
 * Merges the parsed tables of one locale (`[{ file, table }]`) into one. Throws on a key that two
 * files define — strings and plurals share one namespace, as in Compose Resources.
 */
export function mergeTables(parts, where = '') {
  const strings = new Map();
  const plurals = new Map();
  const origin = new Map();
  for (const { file, table } of parts) {
    for (const [source, target] of [
      [table.strings, strings],
      [table.plurals, plurals],
    ]) {
      for (const [key, value] of source) {
        if (origin.has(key)) {
          throw new I18nSourceError(`${where}: "${key}" is defined in both ${origin.get(key)} and ${file}`);
        }
        origin.set(key, file);
        target.set(key, value);
      }
    }
  }
  return { strings, plurals };
}

/** XML character data → text (the XML layer, before Compose escapes). */
export function decodeXmlEntities(text) {
  return text.replace(/&(#x[0-9a-fA-F]+|#\d+|amp|lt|gt|quot|apos);/g, (_, e) => {
    switch (e) {
      case 'amp': return '&';
      case 'lt': return '<';
      case 'gt': return '>';
      case 'quot': return '"';
      case 'apos': return "'";
      default:
        return String.fromCodePoint(e[1] === 'x' ? parseInt(e.slice(2), 16) : parseInt(e.slice(1), 10));
    }
  });
}

/** Compose Resources escapes on already XML-decoded text: only \n, \t and \uXXXX. */
export function decodeComposeEscapes(text) {
  return text.replace(/\\(n|t|u[0-9a-fA-F]{4})/g, (_, e) => {
    if (e === 'n') return '\n';
    if (e === 't') return '\t';
    return String.fromCharCode(parseInt(e.slice(1), 16));
  });
}

const decode = (raw) => decodeComposeEscapes(decodeXmlEntities(raw));

/**
 * Parses one strings.xml → { strings: Map<key, text>, plurals: Map<key, {category: text}> }.
 * Comments are skipped; `translatable="false"` entries are kept (they still render).
 */
export function parseStringsXml(xml) {
  const body = xml.replace(/<!--[\s\S]*?-->/g, '');
  const strings = new Map();
  const plurals = new Map();
  for (const m of body.matchAll(/<string\s+([^>]*?)(\/>|>([\s\S]*?)<\/string>)/g)) {
    const name = attr(m[1], 'name');
    if (!name) throw new I18nSourceError(`<string> without name: ${m[0].slice(0, 80)}`);
    if (/<[a-zA-Z]/.test(m[3] ?? '')) throw new I18nSourceError(`"${name}": inline markup is not supported`);
    strings.set(name, m[2] === '/>' ? '' : decode(m[3]));
  }
  for (const m of body.matchAll(/<plurals\s+([^>]*?)>([\s\S]*?)<\/plurals>/g)) {
    const name = attr(m[1], 'name');
    const forms = {};
    for (const item of m[2].matchAll(/<item\s+([^>]*?)>([\s\S]*?)<\/item>/g)) {
      forms[attr(item[1], 'quantity')] = decode(item[2]);
    }
    if (!forms.other) throw new I18nSourceError(`plurals "${name}" has no "other" form`);
    plurals.set(name, forms);
  }
  return { strings, plurals };
}

function attr(attrs, name) {
  return attrs.match(new RegExp(`\\b${name}="([^"]*)"`))?.[1];
}

/** Placeholders in a text → Map<index, 's' | 'd'>. Throws on one index used with two types. */
export function placeholdersOf(text, where = '') {
  const found = new Map();
  for (const m of text.replace(/%%/g, '').matchAll(/%(\d+)\$([sd])/g)) {
    const index = Number(m[1]);
    if (found.has(index) && found.get(index) !== m[2]) {
      throw new I18nSourceError(`${where}: %${index} used as both %s and %d`);
    }
    found.set(index, m[2]);
  }
  return found;
}

/** Text → JS expression concatenating string literals and argument names. */
export function compileText(text, argName) {
  const parts = [];
  let last = 0;
  const pushLiteral = (s) => {
    if (s) parts.push(JSON.stringify(s.replace(/%%/g, '%')));
  };
  for (const m of text.matchAll(/%%|%(\d+)\$([sd])/g)) {
    if (m[0] === '%%') continue;
    pushLiteral(text.slice(last, m.index));
    parts.push(m[2] === 'd' ? `String(${argName(Number(m[1]))})` : argName(Number(m[1])));
    last = m.index + m[0].length;
  }
  pushLiteral(text.slice(last));
  return parts.length ? parts.join(' + ') : '""';
}

/** Signature of an EN entry: ordered params [{name, type}] and how %N maps onto them. */
export function signatureOf(kind, placeholders, where) {
  const indices = [...placeholders.keys()].sort((a, b) => a - b);
  indices.forEach((index, i) => {
    if (index !== i + 1) throw new I18nSourceError(`${where}: placeholders must be %1..%n without gaps`);
  });
  const tsType = (t) => (t === 'd' ? 'number' : 'string');
  if (kind === 'plural') {
    if (indices.length === 1 && placeholders.get(1) === 'd') {
      return { params: [{ name: 'count', type: 'number' }], argName: () => 'count', quantity: 'count', placeholders };
    }
    return {
      params: [{ name: 'quantity', type: 'number' }, ...indices.map((i) => ({ name: `a${i}`, type: tsType(placeholders.get(i)) }))],
      argName: (i) => `a${i}`,
      quantity: 'quantity',
      placeholders,
    };
  }
  return {
    params: indices.map((i) => ({ name: `a${i}`, type: tsType(placeholders.get(i)) })),
    argName: (i) => `a${i}`,
    placeholders,
  };
}

/** True when every placeholder of a translation exists in the EN signature with the same type. */
export function fitsSignature(placeholders, signature) {
  for (const [index, type] of placeholders) {
    if (signature.placeholders.get(index) !== type) return false;
  }
  return true;
}

function renderParams(signature, used) {
  return signature.params
    .map((p) => `${used.has(p.name) ? p.name : `_${p.name}`}: ${p.type}`)
    .join(', ');
}

function usedNames(expressions, signature) {
  const used = new Set();
  for (const p of signature.params) {
    if (expressions.some((e) => new RegExp(`\\b${p.name}\\b`).test(e))) used.add(p.name);
  }
  if (signature.quantity) used.add(signature.quantity);
  return used;
}

/** One `key: (…) => …` member. */
export function renderEntry(locale, key, entry, signature) {
  if (entry.kind === 'string') {
    const expr = compileText(entry.text, signature.argName);
    return `  ${key}: (${renderParams(signature, usedNames([expr], signature))}): string => ${expr},`;
  }
  const forms = Object.entries(entry.forms).map(([category, text]) => [category, compileText(text, signature.argName)]);
  const used = usedNames(forms.map(([, e]) => e), signature);
  const object = forms.map(([category, expr]) => `${category}: ${expr}`).join(', ');
  return `  ${key}: (${renderParams(signature, used)}): string => selectPlural(${JSON.stringify(locale)}, ${signature.quantity}, { ${object} }),`;
}

function entriesOf(parsed) {
  const entries = new Map();
  for (const [key, text] of parsed.strings) entries.set(key, { kind: 'string', text });
  for (const [key, forms] of parsed.plurals) {
    if (entries.has(key)) throw new I18nSourceError(`"${key}" is both a string and a plural`);
    entries.set(key, { kind: 'plural', forms });
  }
  return entries;
}

function placeholdersOfEntry(entry, where) {
  if (entry.kind === 'string') return placeholdersOf(entry.text, where);
  const merged = new Map();
  for (const text of Object.values(entry.forms)) {
    for (const [i, t] of placeholdersOf(text, where)) {
      if (merged.has(i) && merged.get(i) !== t) throw new I18nSourceError(`${where}: %${i} type differs between forms`);
      merged.set(i, t);
    }
  }
  return merged;
}

const IDENT = /^[A-Za-z_$][\w$]*$/;

/**
 * Builds every generated file's text from parsed tables { en, ru, hi }.
 * @returns {{ files: Record<string, string>, report: Record<string, { keys: number, plurals: number, missingFallsBackToEn?: number, dropped?: string[], orphans?: string[] }> }}
 */
export function buildI18n(tables) {
  const en = entriesOf(tables.en);
  const signatures = new Map();
  const enLines = [];
  for (const [key, entry] of [...en].sort(([a], [b]) => a.localeCompare(b))) {
    if (!IDENT.test(key)) throw new I18nSourceError(`key "${key}" is not a valid identifier`);
    const signature = signatureOf(entry.kind, placeholdersOfEntry(entry, `en/${key}`), `en/${key}`);
    signatures.set(key, { signature, kind: entry.kind });
    enLines.push(renderEntry('en', key, entry, signature));
  }

  const header = '// GENERATED by web/scripts/gen-i18n.mjs from core/designsystem strings.xml — do not edit.\n';
  const files = {
    'en.ts': `${header}import { selectPlural } from '../../i18n/runtime';\n\nexport const en = {\n${enLines.join('\n')}\n};\n\nexport type Messages = typeof en;\n`,
  };
  const report = { en: { keys: en.size, plurals: tables.en.plurals.size } };

  for (const locale of Object.keys(tables).filter((l) => l !== 'en')) {
    const entries = entriesOf(tables[locale]);
    const lines = [];
    const dropped = [];
    const orphans = [];
    for (const [key, entry] of [...entries].sort(([a], [b]) => a.localeCompare(b))) {
      const target = signatures.get(key);
      if (!target) {
        orphans.push(key);
        continue;
      }
      const placeholders = placeholdersOfEntry(entry, `${locale}/${key}`);
      if (target.kind !== entry.kind || !fitsSignature(placeholders, target.signature)) {
        dropped.push(key);
        continue;
      }
      lines.push(renderEntry(locale, key, entry, target.signature));
    }
    files[`${locale}.ts`] =
      `${header}import { selectPlural } from '../../i18n/runtime';\nimport type { Messages } from './en';\n\n` +
      `export const ${locale}: Partial<Messages> = {\n${lines.join('\n')}\n};\n`;
    report[locale] = {
      keys: lines.length,
      plurals: tables[locale].plurals.size,
      missingFallsBackToEn: en.size - lines.length,
      dropped,
      orphans,
    };
  }

  const others = Object.keys(tables).filter((l) => l !== 'en');
  files['index.ts'] =
    `${header}import { en, type Messages } from './en';\n\n` +
    `export { en };\nexport type { Messages };\nexport type MessageKey = keyof Messages;\n` +
    `export const LOCALES = ${JSON.stringify(['en', ...others])} as const;\n` +
    `export type Locale = (typeof LOCALES)[number];\n\n` +
    `/** EN is bundled; other locales load on demand and fall back to EN key by key. */\n` +
    `export async function loadMessages(locale: Locale): Promise<Messages> {\n` +
    `  switch (locale) {\n` +
    others.map((l) => `    case '${l}':\n      return { ...en, ...(await import('./${l}')).${l} };\n`).join('') +
    `    default:\n      return en;\n  }\n}\n`;
  return { files, report };
}

function main() {
  const tables = {};
  for (const { code, dir } of LOCALES) {
    const parts = SOURCE_FILES.filter((file, i) => i === 0 || existsSync(resolve(RES_DIR, dir, file))).map((file) => ({
      file,
      table: parseStringsXml(readFileSync(resolve(RES_DIR, dir, file), 'utf8')),
    }));
    tables[code] = mergeTables(parts, dir);
  }
  const { files, report } = buildI18n(tables);
  mkdirSync(OUT_DIR, { recursive: true });
  for (const [name, text] of Object.entries(files)) writeFileSync(resolve(OUT_DIR, name), text);
  for (const [locale, r] of Object.entries(report)) {
    const extra = locale === 'en' ? '' : `, ${r.missingFallsBackToEn} fall back to EN, ${r.dropped.length} dropped (placeholder mismatch), ${r.orphans.length} not in EN`;
    console.log(`[gen-i18n] ${locale}: ${r.keys} keys, ${r.plurals} plurals${extra}`);
    if (r.dropped?.length) console.warn(`[gen-i18n] ${locale} dropped: ${r.dropped.join(', ')}`);
  }
}

if (process.argv[1] && import.meta.url === pathToFileURL(process.argv[1]).href) {
  try {
    main();
  } catch (error) {
    console.error(`[gen-i18n] FAILED: ${error.message}`);
    process.exit(1);
  }
}
