import { mkdirSync, readFileSync, writeFileSync } from 'node:fs';
import { dirname, resolve } from 'node:path';
import { gzipSync } from 'node:zlib';

const [citiesFile, adminFile, countriesFile, outputFile] = process.argv.slice(2);
if (!citiesFile || !adminFile || !countriesFile || !outputFile) {
  throw new Error('Usage: node build-geonames.mjs <cities500.txt> <admin1CodesASCII.txt> <countryInfo.txt> <output.places>');
}

function table(file) {
  return readFileSync(file, 'utf8').split(/\r?\n/).filter((line) => line && !line.startsWith('#'));
}

// Keep the same Unicode normalization as PlaceSearch.kt.
function normalize(text) {
  return text.normalize('NFKD').replace(/\p{M}+/gu, '').toLowerCase()
    .replace(/[^\p{L}\p{N}]+/gu, ' ').trim();
}

const regions = new Map(table(adminFile).map((line) => {
  const [code, name, ascii] = line.split('\t');
  return [code, { name, ascii }];
}));
const countries = new Map(table(countriesFile).map((line) => {
  const [iso, iso3, , , name] = line.split('\t');
  return [iso, { name, iso3 }];
}));
const canadianAbbreviations = {
  Alberta: 'AB', 'British Columbia': 'BC', Manitoba: 'MB', 'New Brunswick': 'NB',
  'Newfoundland and Labrador': 'NL', 'Northwest Territories': 'NT', 'Nova Scotia': 'NS',
  Nunavut: 'NU', Ontario: 'ON', 'Prince Edward Island': 'PE', Quebec: 'QC',
  Saskatchewan: 'SK', Yukon: 'YT',
};
const rows = [];
for (const line of table(citiesFile)) {
  const [id, name, ascii, alternateNames, latitude, longitude, , feature, iso, , admin] = line.split('\t', 11);
  if (feature === 'PPLX') continue; // City districts duplicate the same download center suggestions.
  const lat = Number(latitude);
  const lon = Number(longitude);
  const population = Number(line.split('\t')[14]);
  if (!/^\d+$/.test(id) || !name || !Number.isFinite(lat) || !Number.isFinite(lon) || !Number.isSafeInteger(population)) continue;
  const country = countries.get(iso);
  const region = regions.get(`${iso}.${admin}`);
  const detail = [...new Set([region?.name, country?.name ?? iso].filter(Boolean))].join(', ');
  const nameKeys = new Set([normalize(name), normalize(ascii)].filter(Boolean));
  // Keep a few aliases for larger cities without making the mobile database much larger.
  if (population >= 15_000) {
    for (const alias of alternateNames.split(',')) {
      if (nameKeys.size >= 8) break;
      if (!/^[\p{Script=Latin}\p{M} ,.'’\-]{2,60}$/u.test(alias)) continue;
      const key = normalize(alias);
      if (key) nameKeys.add(key);
    }
  }
  const regionAbbreviation = iso === 'US' ? admin : iso === 'CA' ? canadianAbbreviations[region?.ascii] : '';
  const areaKeys = new Set(normalize([
    detail, region?.ascii, iso, country?.iso3, regionAbbreviation, iso === 'GB' ? 'UK' : '',
  ].filter(Boolean).join(' ')).split(' ').filter(Boolean));
  rows.push([Array.from(nameKeys).join('|'), Array.from(areaKeys).join(' '), population, id, name, detail,
    lat.toFixed(5), lon.toFixed(5)].join('\t'));
}

if (rows.length < 150_000) throw new Error('Unexpectedly small worldwide city directory');
const destination = resolve(outputFile);
mkdirSync(dirname(destination), { recursive: true });
writeFileSync(destination, gzipSync(['commscord-places-v1', ...rows, ''].join('\n'), { level: 9 }));
console.log(`Wrote ${rows.length} populated places to ${destination}`);
