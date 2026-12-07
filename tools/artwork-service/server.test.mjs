import assert from 'node:assert/strict';
import { once } from 'node:events';
import { randomUUID } from 'node:crypto';
import { mkdtemp, readdir, rm } from 'node:fs/promises';
import { request as httpRequest } from 'node:http';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { setTimeout as delay } from 'node:timers/promises';
import { test } from 'node:test';
import sharp from 'sharp';
import { createArtworkServer } from './server.mjs';

const installation = 'e2fbafde-237b-4aee-b53a-f577dc6f63f3';
const original = await sharp({ create: { width: 40, height: 24, channels: 3, background: 'cornflowerblue' } })
  .withExif({ IFD0: { Artist: 'private metadata' } }).jpeg().toBuffer();

async function start(t, overrides = {}, options = {}) {
  const { directory: existingDirectory, ...serverOptions } = options;
  const directory = existingDirectory ?? await mkdtemp(join(tmpdir(), 'commscord-artwork-'));
  const provider = {
    flagged: async () => false,
    generate: async () => original,
    edit: async () => original,
    ...overrides,
  };
  const server = await createArtworkServer({ provider, publicOrigin: 'https://artwork.example', directory, ...serverOptions });
  const socketPath = process.platform === 'win32' ? `\\\\.\\pipe\\commscord-${randomUUID()}` : join(directory, 'api.sock');
  server.listen(socketPath);
  await once(server, 'listening');
  const close = () => server.listening ? new Promise(resolve => server.close(resolve)) : Promise.resolve();
  t.after(async () => {
    await close();
    if (!existingDirectory) await rm(directory, { recursive: true, force: true });
  });
  function request(path, method, headers = {}, body) {
    return new Promise((resolve, reject) => {
      const req = httpRequest({ socketPath, method, path, headers, agent: false }, async res => {
        try {
          const chunks = [];
          for await (const chunk of res) chunks.push(chunk);
          resolve(new Response(method === 'HEAD' ? null : Buffer.concat(chunks), {
            status: res.statusCode, headers: res.headers,
          }));
        } catch (error) { reject(error); }
      });
      req.on('error', reject).end(body);
    });
  }
  function post(path, body = original, contentType = 'image/jpeg', token = installation) {
    return request(path, 'POST', { 'Content-Type': contentType, 'X-CommsCord-Installation': token }, body);
  }
  function regional(input, path = '/v1/regional-scene') {
    return request(path, 'POST', { 'Content-Type': 'application/json' }, JSON.stringify(input));
  }
  return { directory, post, regional, close, get: (path, method = 'GET') => request(path, method) };
}

test('road generation is moderated before and after the provider returns a private preview', async t => {
  const steps = [];
  const api = await start(t, {
    flagged: async input => { steps.push(typeof input === 'string' ? 'prompt check' : 'image check'); return false; },
    generate: async prompt => {
      steps.push('generate');
      assert.match(prompt, /night highway/);
      assert.match(prompt, /family-friendly/);
      return original;
    },
  });
  const response = await api.post('/v1/road', JSON.stringify({ prompt: 'night highway' }), 'application/json');
  assert.equal(response.status, 200);
  assert.equal(response.headers.get('content-type'), 'image/jpeg');
  assert.equal(response.headers.get('cache-control'), 'no-store');
  const preview = Buffer.from(await response.arrayBuffer());
  const { width, height, exif } = await sharp(preview).metadata();
  assert.equal(width, 1024);
  assert.equal(height, 1024);
  assert.equal(exif, undefined);
  assert.deepEqual(steps, ['prompt check', 'generate', 'image check']);
  assert.deepEqual((await readdir(api.directory)).filter(name => name.endsWith('.jpg')), []);

  const publish = await api.post('/v1/artwork', preview);
  assert.equal(publish.status, 201);
  const { url } = await publish.json();
  assert.match(url, /^https:\/\/artwork\.example\/artwork\/[A-Za-z0-9_-]{32}\.jpg$/);
  const artwork = new URL(url).pathname;
  const publicImage = await api.get(artwork);
  assert.equal(publicImage.status, 200);
  assert.equal(publicImage.headers.get('content-type'), 'image/jpeg');
  const published = await sharp(Buffer.from(await publicImage.arrayBuffer())).metadata();
  assert.equal(published.width, 1024);
  assert.equal(published.exif, undefined);
  assert.equal((await api.get(artwork, 'HEAD')).status, 200);
  assert.equal((await api.get('/artwork/not-a-real-image.jpg')).status, 404);
  assert.equal(steps.at(-1), 'image check');
});

test('car style uses the normalized photo and only predefined style instructions', async t => {
  const steps = [];
  const api = await start(t, {
    flagged: async image => { steps.push('photo check'); assert.ok(Buffer.isBuffer(image)); return false; },
    edit: async (image, prompt) => {
      steps.push('edit');
      const metadata = await sharp(image).metadata();
      assert.equal(metadata.exif, undefined);
      assert.equal(metadata.width, 1024);
      assert.match(prompt, /16-bit pixel artwork/);
      assert.match(prompt, /same car/);
      return original;
    },
  });
  assert.equal((await api.post('/v1/car?style=anything')).status, 400);
  const response = await api.post('/v1/car?style=pixel');
  assert.equal(response.status, 200);
  await response.arrayBuffer();
  assert.deepEqual(steps, ['photo check', 'edit', 'photo check']);
  assert.deepEqual((await readdir(api.directory)).filter(name => name.endsWith('.jpg')), []);
});

test('refuses unsafe prompts, input photos, and publish requests before any hosted file exists', async t => {
  const api = await start(t, {
    flagged: async () => true,
    generate: async () => assert.fail('Blocked prompt was sent to the generator'),
    edit: async () => assert.fail('Blocked photo was sent to the editor'),
  });
  assert.equal((await api.post('/v1/road', '{"prompt":"blocked"}', 'application/json')).status, 422);
  assert.equal((await api.post('/v1/car?style=cinematic')).status, 422);
  assert.equal((await api.post('/v1/artwork')).status, 422);
  assert.deepEqual((await readdir(api.directory)).filter(name => name.endsWith('.jpg')), []);
});

test('refuses flagged outputs and closes publishing if moderation fails', async t => {
  const rejected = await start(t, { flagged: async input => typeof input !== 'string' });
  assert.equal((await rejected.post('/v1/road', '{"prompt":"a lake"}', 'application/json')).status, 422);
  const unavailable = await start(t, { flagged: async () => { throw new Error('provider unavailable'); } });
  assert.equal((await unavailable.post('/v1/artwork')).status, 502);
  assert.deepEqual((await readdir(unavailable.directory)).filter(name => name.endsWith('.jpg')), []);
});

test('rejects invalid installation IDs and malformed uploads', async t => {
  const api = await start(t);
  assert.equal((await api.post('/v1/artwork', original, 'image/jpeg', 'incorrect')).status, 400);
  assert.equal((await api.post('/v1/artwork', original, 'image/png')).status, 415);
  assert.equal((await api.post('/v1/artwork', Buffer.from('not an image'))).status, 400);
  assert.equal((await api.post('/v1/artwork', Buffer.alloc(3 * 1024 * 1024 + 1))).status, 413);
});

test('renders share a daily per-installation budget and publish uses a separate budget', async t => {
  const api = await start(t);
  const body = '{"prompt":"a lake"}';
  for (let attempt = 0; attempt < 3; attempt++) {
    const preview = await api.post('/v1/road', body, 'application/json');
    assert.equal(preview.status, 200);
    await preview.arrayBuffer();
  }
  const denied = await api.post('/v1/car?style=pixel');
  assert.equal(denied.status, 429);
  assert.equal(denied.headers.get('x-artwork-limit'), 'daily');
  assert.equal((await api.post('/v1/artwork')).status, 201);
  const other = await api.post('/v1/road', body, 'application/json', '09678aa1-434d-47a6-8ce5-1e92703f4b1a');
  assert.equal(other.status, 200);
  await other.arrayBuffer();
});

test('the global limit stops rendering even after an installation ID changes', async t => {
  let renders = 0;
  const api = await start(t, { generate: async () => { renders++; return original; } }, { maxRendersPerDay: 1 });
  const body = '{"prompt":"a lake"}';
  const first = await api.post('/v1/road', body, 'application/json');
  assert.equal(first.status, 200);
  await first.arrayBuffer();
  const second = await api.post('/v1/road', body, 'application/json', '09678aa1-434d-47a6-8ce5-1e92703f4b1a');
  assert.equal(second.status, 429);
  assert.equal(renders, 1);
});

test('two regional clients share one render and the same public JPEG across trips and a restart', async t => {
  let renders = 0;
  const api = await start(t, {
    generate: async prompt => {
      renders++;
      assert.match(prompt, /Shuswap/);
      await delay(30);
      return original;
    },
  }, { maxRendersPerDay: 1 });
  const scene = { region: 'ca-bc-shuswap' };
  const [first, second] = await Promise.all([api.regional(scene), api.regional(scene)]);
  const hit = await api.regional(scene);
  for (const res of [first, second, hit]) assert.equal(res.status, 200);
  const url = first.headers.get('content-location');
  assert.equal(hit.headers.get('content-location'), url);
  assert.equal(second.headers.get('content-location'), url);
  assert.match(url, /^https:\/\/artwork\.example\/artwork\/[A-Za-z0-9_-]{32}\.jpg$/);
  const hosted = await api.get(new URL(url).pathname);
  assert.equal(hosted.status, 200);
  const picture = Buffer.from(await first.arrayBuffer());
  assert.deepEqual(Buffer.from(await second.arrayBuffer()), picture);
  assert.deepEqual(Buffer.from(await hit.arrayBuffer()), picture);
  assert.deepEqual(Buffer.from(await hosted.arrayBuffer()), picture);
  assert.equal((await api.get(new URL(url).pathname, 'HEAD')).status, 200);
  assert.equal((await api.regional({ region: 'ca-bc-okanagan' })).status, 429);
  assert.equal(renders, 1);

  await api.close();
  const restarted = await start(t, {
    generate: async () => assert.fail('Cached region was rendered again after restart'),
  }, { directory: api.directory, maxRendersPerDay: 1 });
  const again = await restarted.regional(scene);
  assert.equal(again.status, 200);
  assert.equal(again.headers.get('content-location'), url);
  assert.deepEqual(Buffer.from(await again.arrayBuffer()), picture);
  await restarted.close();
});

test('only a stable region key is accepted and different regions select different scenes', async t => {
  const prompts = [];
  const api = await start(t, { generate: async prompt => { prompts.push(prompt); return original; } });
  const scene = { region: 'ca-bc-metro-vancouver' };
  for (const invalid of [{ ...scene, latitude: 49 }, { ...scene, route: [] }, { region: 'my street' },
    { ...scene, variant: 0 }, { region: 'cell-180-16' }, { ...scene, style: 'natural' }, null]) {
    assert.equal((await api.regional(invalid)).status, 400);
  }
  assert.equal((await api.regional(scene, '/v1/regional-scene?longitude=-123')).status, 400);
  assert.equal((await api.regional({ region: 'cell-179-0' })).status, 404);
  const urls = new Set();
  for (const input of [scene, { region: 'ca-bc-shuswap' }, { region: 'cell-141-179' }]) {
    const response = await api.regional(input);
    assert.equal(response.status, 200);
    urls.add(response.headers.get('content-location'));
  }
  assert.equal(urls.size, 3);
  assert.match(prompts[0], /Metro Vancouver/);
  assert.match(prompts[1], /Shuswap/);
  assert.match(prompts[2], /London/);
});

test('a rejected regional image leaves no cached file and a later attempt can succeed', async t => {
  let reject = true;
  const api = await start(t, { flagged: async () => reject });
  const scene = () => api.regional({ region: 'ca-bc-shuswap' });
  assert.equal((await scene()).status, 422);
  assert.deepEqual((await readdir(api.directory)).filter(name => name.endsWith('.jpg')), []);
  reject = false;
  assert.equal((await scene()).status, 200);
});
