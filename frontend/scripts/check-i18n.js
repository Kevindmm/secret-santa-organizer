import { readFileSync } from 'node:fs';

const LOCALES = ['es', 'en'];
const PLACEHOLDER = /\{([a-zA-Z0-9_]+)\}/g;

/** @param {string} locale */
function readMessages(locale) {
  const path = new URL(
    `../src/lib/i18n/messages/${locale}.json`,
    import.meta.url
  );
  return JSON.parse(readFileSync(path, 'utf8'));
}

/** @param {string} text */
function placeholders(text) {
  return new Set(Array.from(text.matchAll(PLACEHOLDER), (match) => match[1]));
}

const dictionaries = Object.fromEntries(
  LOCALES.map((locale) => [locale, readMessages(locale)])
);
const reference = dictionaries.es;
const errors = [];

for (const locale of LOCALES) {
  if (locale === 'es') continue;

  const dictionary = dictionaries[locale];

  for (const key of Object.keys(reference)) {
    if (!(key in dictionary)) {
      errors.push(`Missing in ${locale}.json: ${key}`);
    }
  }

  for (const key of Object.keys(dictionary)) {
    if (!(key in reference)) {
      errors.push(`Missing in es.json: ${key}`);
    }
  }

  for (const key of Object.keys(reference)) {
    if (!(key in dictionary)) continue;

    const expected = placeholders(reference[key]);
    const actual = placeholders(dictionary[key]);

    for (const name of expected) {
      if (!actual.has(name)) {
        errors.push(
          `Placeholder {${name}} missing in ${locale}.json: ${key}`
        );
      }
    }

    for (const name of actual) {
      if (!expected.has(name)) {
        errors.push(
          `Unexpected placeholder {${name}} in ${locale}.json: ${key}`
        );
      }
    }
  }
}

if (errors.length > 0) {
  console.error('i18n dictionaries are not in sync:');
  for (const error of errors) console.error(`- ${error}`);
  process.exitCode = 1;
} else {
  console.log(
    `i18n dictionaries are in sync (${Object.keys(reference).length} keys).`
  );
}
