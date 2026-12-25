// Runtime helpers the generated message modules (src/generated/i18n) call into.

type PluralForms = Partial<Record<Intl.LDMLPluralRule, string>> & { other: string };

const pluralRules = new Map<string, Intl.PluralRules>();

function rulesFor(locale: string): Intl.PluralRules {
  let rules = pluralRules.get(locale);
  if (!rules) {
    rules = new Intl.PluralRules(locale);
    pluralRules.set(locale, rules);
  }
  return rules;
}

/** CLDR plural selection (ru: one/few/many/other, hi and en: one/other); `other` covers any gap. */
export function selectPlural(locale: string, quantity: number, forms: PluralForms): string {
  return forms[rulesFor(locale).select(quantity)] ?? forms.other;
}
