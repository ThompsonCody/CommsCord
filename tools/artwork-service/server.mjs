import { createHash, randomBytes } from 'node:crypto';
import { createReadStream } from 'node:fs';
import { mkdir, rename, stat, unlink, writeFile } from 'node:fs/promises';
import { createServer } from 'node:http';
import { resolve } from 'node:path';
import { DatabaseSync } from 'node:sqlite';
import { pipeline } from 'node:stream/promises';
import sharp from 'sharp';
import { ImageProviderError } from './openai.mjs';
import { scenePrompt, validRegionKey } from './regional-scenes.mjs';

const imageLimit = 3 * 1024 * 1024;
const edge = 1024;
const jpeg = 'image/jpeg';
const json = 'application/json';
const styles = new Map([
  ['cinematic', 'cinematic automotive photography with dramatic lighting'],
  ['illustration', 'clean hand-drawn automotive illustration with bold ink lines'],
  ['pixel', 'detailed 16-bit pixel artwork with a limited color palette'],
]);
const artworkFile = /^\/artwork\/([A-Za-z0-9_-]{32}\.jpg)$/;

class ArtworkError extends Error {
  constructor(status, code) {
    super(code);
    this.status = status;
  }
}

const digest = value => createHash('sha256').update(value).digest();

function respond(response, status, type, body, otherHeaders = {}) {
  response.writeHead(status, {
    'Content-Type': type, 'Content-Length': Buffer.byteLength(body), 'X-Content-Type-Options': 'nosniff',
    'Cache-Control': 'no-store', ...otherHeaders,
  });
  response.end(body);
}

function sendJson(response, status, value) {
  respond(response, status, json, JSON.stringify(value));
}

async function readBody(request, type, limit) {
  if (request.headers['content-type']?.split(';', 1)[0]?.toLowerCase() !== type) {
    throw new ArtworkError(415, 'unsupported_content_type');
  }
  if (Number(request.headers['content-length']) > limit) throw new ArtworkError(413, 'body_too_large');
  const chunks = [];
  let size = 0;
  for await (const chunk of request.iterator({ destroyOnReturn: false })) {
    size += chunk.length;
    if (size > limit) throw new ArtworkError(413, 'body_too_large');
    chunks.push(chunk);
  }
  if (size === 0) throw new ArtworkError(400, 'empty_body');
  return Buffer.concat(chunks, size);
}

async function normalize(bytes, source) {
  try {
    const picture = sharp(bytes, { limitInputPixels: 12_000_000, failOn: 'error' });
    const metadata = await picture.metadata();
    if ((source && metadata.format !== 'jpeg') || (metadata.pages ?? 1) !== 1) throw new Error('Unsupported image');
    const result = await picture.autoOrient()
      .resize(edge, edge, { fit: 'contain', background: '#0c1424' })
      .flatten({ background: '#0c1424' })
      .jpeg({ quality: 88 })
      .toBuffer();
    if (result.length > imageLimit) throw new Error('Image exceeds byte limit');
    return result;
  } catch {
    throw new ArtworkError(source ? 400 : 502, source ? 'invalid_image' : 'invalid_provider_image');
  }
}

async function approve(provider, input) {
  if (await provider.flagged(input) !== false) throw new ArtworkError(422, 'safety_check');
}

async function roadPreview(provider, request) {
  const body = await readBody(request, json, 4_096);
  let prompt;
  try {
    prompt = JSON.parse(body.toString('utf8'))?.prompt;
  } catch {
    throw new ArtworkError(400, 'invalid_prompt');
  }
  if (typeof prompt !== 'string' || !prompt.trim() || prompt.trim().length > 300) {
    throw new ArtworkError(400, 'invalid_prompt');
  }
  prompt = prompt.trim();
  await approve(provider, prompt);
  const requestPrompt = [
    'Make one square, family-friendly image for a Discord activity card.',
    'Keep it safe for work. Exclude sexual content, nudity, graphic violence, hate symbols, and readable signs or plates.',
    'Use the following text as visual inspiration only.',
    JSON.stringify(prompt),
  ].join('\n');
  const preview = await normalize(await provider.generate(requestPrompt), false);
  await approve(provider, preview);
  return preview;
}

async function carPreview(provider, request, style) {
  if (!styles.has(style)) throw new ArtworkError(400, 'invalid_style');
  const photo = await normalize(await readBody(request, jpeg, imageLimit), true);
  await approve(provider, photo);
  const prompt = [
    `Restyle the uploaded car photo as ${styles.get(style)} for a square Discord activity card.`,
    'Keep the same car, color, body shape, and recognizable details. Keep the whole car visible.',
    'Use a family-friendly setting. Omit people, readable license plates, and identifying text.',
  ].join(' ');
  const preview = await normalize(await provider.edit(photo, prompt), false);
  await approve(provider, preview);
  return preview;
}

async function publishArtwork(provider, request, directory, publicOrigin) {
  const picture = await normalize(await readBody(request, jpeg, imageLimit), true);
  await approve(provider, picture);
  const name = `${randomBytes(24).toString('base64url')}.jpg`;
  await writeFile(resolve(directory, name), picture, { flag: 'wx', mode: 0o600 });
  return { url: `${publicOrigin}/artwork/${name}` };
}

async function serveArtwork(response, directory, name, head, cacheControl = 'public, max-age=3600') {
  const path = resolve(directory, name);
  const info = await stat(path).catch(error => {
    if (error.code === 'ENOENT') throw new ArtworkError(404, 'not_found');
    throw error;
  });
  if (!info.isFile()) throw new ArtworkError(404, 'not_found');
  response.writeHead(200, {
    'Content-Type': jpeg, 'Content-Length': info.size,
    'Cache-Control': cacheControl, 'X-Content-Type-Options': 'nosniff', 'X-Robots-Tag': 'noindex, nofollow',
  });
  if (head) response.end();
  else await pipeline(createReadStream(path), response);
}

export async function createArtworkServer({ provider, publicOrigin, directory, maxPerHour = 60, maxRendersPerDay = 30 }) {
  const origin = new URL(publicOrigin);
  if (origin.protocol !== 'https:' || origin.username || origin.password || origin.pathname !== '/' ||
      origin.search || origin.hash || origin.origin.length > 240) {
    throw new Error('ARTWORK_PUBLIC_ORIGIN must be a public HTTPS origin');
  }
  if (!Number.isInteger(maxPerHour) || maxPerHour < 1) throw new Error('ARTWORK_MAX_PER_HOUR must be a positive integer');
  if (!Number.isInteger(maxRendersPerDay) || maxRendersPerDay < 1) throw new Error('ARTWORK_RENDERS_PER_DAY must be a positive integer');
  directory = resolve(directory);
  await mkdir(directory, { recursive: true, mode: 0o700 });
  const quota = new DatabaseSync(resolve(directory, 'quota.sqlite'));
  quota.exec('PRAGMA busy_timeout = 2500; CREATE TABLE IF NOT EXISTS daily_usage (day TEXT, bucket TEXT, used INTEGER, PRIMARY KEY (day, bucket))');
  const prune = quota.prepare('DELETE FROM daily_usage WHERE day < ?');
  const increment = quota.prepare(`
    INSERT INTO daily_usage VALUES (?, ?, 1)
    ON CONFLICT (day, bucket) DO UPDATE SET used = used + 1 WHERE used < ?
  `);
  function reserve(now, installation, publishing) {
    const day = new Date(now).toISOString().slice(0, 10);
    const scope = publishing ? 'publish' : 'render';
    quota.exec('BEGIN IMMEDIATE');
    try {
      prune.run(day);
      if (!increment.run(day, `${scope}:total`, publishing ? maxRendersPerDay * 2 : maxRendersPerDay).changes ||
          (installation && !increment.run(day, `${scope}:${digest(installation).toString('hex')}`, publishing ? 6 : 3).changes)) {
        throw new ArtworkError(429, 'daily_limit');
      }
      quota.exec('COMMIT');
    } catch (error) {
      quota.exec('ROLLBACK');
      throw error;
    }
  }
  const recentRequests = [];
  let active = 0;
  const sceneRenders = new Map();

  function admit(installation, publishing = false) {
    const now = Date.now();
    while (recentRequests.length && now - recentRequests[0] >= 3_600_000) recentRequests.shift();
    if (active >= 2 || recentRequests.length >= maxPerHour) throw new ArtworkError(429, 'artwork_busy');
    reserve(now, installation, publishing);
    recentRequests.push(now);
    active++;
  }

  async function ensureScene(region, path) {
    const cached = await stat(path).catch(error => {
      if (error.code !== 'ENOENT') throw error;
      return null;
    });
    if (cached?.isFile()) return;

    const prompt = await scenePrompt(region);
    if (!prompt) throw new ArtworkError(404, 'region_unavailable');
    // Region requests are anonymous. Only a cache miss uses the shared render budget.
    admit(null);
    try {
      const picture = await normalize(await provider.generate(prompt), false);
      await approve(provider, picture);
      const temp = resolve(directory, `${randomBytes(16).toString('hex')}.tmp`);
      try {
        await writeFile(temp, picture, { flag: 'wx', mode: 0o600 });
        await rename(temp, path);
      } finally {
        await unlink(temp).catch(error => { if (error.code !== 'ENOENT') throw error; });
      }
    } finally {
      active--;
    }
  }

  async function regionalScene(request, response) {
    const body = await readBody(request, json, 512);
    let scene;
    try { scene = JSON.parse(body); } catch { throw new ArtworkError(400, 'invalid_scene'); }
    const region = scene?.region;
    if (!validRegionKey(region) || Object.keys(scene).length !== 1) throw new ArtworkError(400, 'invalid_scene');

    const name = `${digest(`shared-road-scene-v1/${region}`).subarray(0, 24).toString('base64url')}.jpg`;
    let rendering = sceneRenders.get(region);
    if (!rendering) {
      // Share the disk lookup as well as generation so a stale cache miss can't start a second render.
      rendering = ensureScene(region, resolve(directory, name)).finally(() => sceneRenders.delete(region));
      sceneRenders.set(region, rendering);
    }
    await rendering;
    response.setHeader('Content-Location', `${origin.origin}/artwork/${name}`);
    return serveArtwork(response, directory, name, false, 'no-store');
  }

  const server = createServer({ requestTimeout: 40_000, headersTimeout: 15_000 }, async (request, response) => {
    let admitted = false;
    try {
      const url = new URL(request.url, 'http://artwork.local');
      const file = artworkFile.exec(url.pathname);
      const { method } = request;
      if (file && (method === 'GET' || method === 'HEAD')) {
        return await serveArtwork(response, directory, file[1], method === 'HEAD');
      }
      if (method === 'GET' && url.pathname === '/healthz') return sendJson(response, 200, { ok: true });
      if (method === 'POST' && url.pathname === '/v1/regional-scene') {
        if (url.search) throw new ArtworkError(400, 'invalid_scene');
        return await regionalScene(request, response);
      }
      if (method !== 'POST' || !['/v1/road', '/v1/car', '/v1/artwork'].includes(url.pathname)) {
        throw new ArtworkError(404, 'not_found');
      }
      const installation = request.headers['x-commscord-installation'];
      if (typeof installation !== 'string' || !/^[a-f0-9]{8}-[a-f0-9]{4}-4[a-f0-9]{3}-[89ab][a-f0-9]{3}-[a-f0-9]{12}$/.test(installation)) {
        throw new ArtworkError(400, 'invalid_installation');
      }

      admit(installation, url.pathname === '/v1/artwork');
      admitted = true;

      if (url.pathname === '/v1/road') return respond(response, 200, jpeg, await roadPreview(provider, request));
      if (url.pathname === '/v1/car') {
        return respond(response, 200, jpeg, await carPreview(provider, request, url.searchParams.get('style')));
      }
      return sendJson(response, 201, await publishArtwork(provider, request, directory, origin.origin));
    } catch (error) {
      request.resume();
      if (response.headersSent || response.destroyed) return response.destroy();
      if (error instanceof ArtworkError) {
        if (error.message === 'daily_limit') response.setHeader('X-Artwork-Limit', 'daily');
        return sendJson(response, error.status, { error: error.message });
      }
      if (error instanceof ImageProviderError && error.blocked) return sendJson(response, 422, { error: 'safety_check' });
      return sendJson(response, 502, { error: 'artwork_unavailable' });
    } finally {
      if (admitted) active--;
    }
  });
  server.once('close', () => quota.close());
  return server;
}
