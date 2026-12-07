import { createReadStream } from 'node:fs';
import { createInterface } from 'node:readline';
import { createGunzip } from 'node:zlib';

const landscapes = new Map([
  ['ca-bc-shuswap', 'the Shuswap area of British Columbia, with forested lake shores and low mountain ridges'],
  ['ca-bc-metro-vancouver', 'Metro Vancouver, British Columbia, with coastal inlets, city silhouettes and the North Shore mountains'],
  ['ca-bc-fraser-valley', 'the Fraser Valley of British Columbia, with river flats, farmland and steep mountain walls'],
  ['ca-bc-okanagan', 'the Okanagan Valley of British Columbia, with dry hills, orchards and long lakes'],
  ['ca-bc-kamloops', 'the Kamloops area of British Columbia, with sagebrush hills and the Thompson River valley'],
]);

export function validRegionKey(region) {
  if (typeof region !== 'string') return false;
  if (landscapes.has(region)) return true;
  const match = /^cell-(0|[1-9]\d{0,2})-(0|[1-9]\d{0,2})$/.exec(region);
  return !!match && Number(match[1]) < 180 && Number(match[2]) < 360;
}

// Reuse the project's offline GeoNames catalogue to give broad cells meaningful place names.
// Keep only the largest settlement in each cell. No driver coordinates reach this lookup.
async function readPlaces() {
  const file = process.env.ARTWORK_PLACES_FILE ?? new URL('../../app/src/main/assets/places/world.places', import.meta.url);
  const source = createReadStream(file);
  const decoded = createGunzip();
  source.on('error', error => decoded.destroy(error)).pipe(decoded);
  const rows = createInterface({ input: decoded, crlfDelay: Infinity });
  const places = new Map();
  for await (const row of rows) {
    const fields = row.split('\t');
    if (fields.length !== 8) continue;
    const [, , pop, , name, area, lat, lon] = fields;
    const key = `cell-${Math.min(179, Math.floor(+lat + 90))}-${Math.min(359, Math.floor(+lon + 180))}`;
    if (!places.has(key) || places.get(key).population < +pop) {
      places.set(key, { population: +pop, name: `${name}, ${area}` });
    }
  }
  return places;
}

let placeIndex;
export async function scenePrompt(region) {
  let landscape = landscapes.get(region);
  if (!landscape) {
    placeIndex ??= readPlaces().catch(error => { placeIndex = undefined; throw error; });
    const place = (await placeIndex).get(region);
    if (!place) return null;
    landscape = `the wider area around ${place.name}`;
  }
  return [
    `Create one square, family-friendly landscape representative of ${landscape}.`,
    'Natural landscape photography in daylight, with a road in the foreground and a wide view of the region.',
    'Make the scene legible as a small Discord thumbnail. Omit people, labels, signs and text.',
  ].join(' ');
}
