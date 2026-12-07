import assert from 'node:assert/strict';
import { test } from 'node:test';
import { ImageProviderError, openAiImages } from './openai.mjs';

test('OpenAI adapter sends text and media moderation, generation JSON, and edit multipart', async () => {
  const calls = [];
  const sample = Buffer.from([255, 216, 255]);
  const provider = openAiImages({ apiKey: 'fixture', fetcher: async (url, options) => {
    calls.push({ url, ...options });
    if (url.endsWith('/moderations')) return Response.json({ results: [{ flagged: false }] });
    return Response.json({ data: [{ b64_json: sample.toString('base64') }] });
  } });
  assert.equal(await provider.flagged('night road'), false);
  assert.equal(await provider.flagged(sample), false);
  assert.deepEqual(await provider.generate('night road'), sample);
  assert.deepEqual(await provider.edit(sample, 'car style'), sample);
  assert.deepEqual(calls.map(call => new URL(call.url).pathname), [
    '/v1/moderations', '/v1/moderations', '/v1/images/generations', '/v1/images/edits',
  ]);
  assert.equal(JSON.parse(calls[0].body).input, 'night road');
  assert.match(JSON.parse(calls[1].body).input[0].image_url.url, /^data:image\/jpeg;base64,/);
  assert.equal(JSON.parse(calls[2].body).moderation, 'auto');
  assert.equal(JSON.parse(calls[2].body).size, '1024x1024');
  assert.equal(calls[3].body.get('image').name, 'car.jpg');
  assert.equal(calls[3].body.get('output_format'), 'jpeg');
  assert.equal(calls[3].headers.Authorization, 'Bearer fixture');
});

test('OpenAI adapter treats missing moderation verdicts as errors and recognizes policy rejections', async () => {
  const malformed = openAiImages({ apiKey: 'fixture', fetcher: async () => Response.json({ results: [{}] }) });
  await assert.rejects(malformed.flagged('scene'), ImageProviderError);
  const rejected = openAiImages({ apiKey: 'fixture', fetcher: async () => Response.json(
    { error: { code: 'content_policy_violation' } }, { status: 400 },
  ) });
  await assert.rejects(rejected.generate('scene'), error => error instanceof ImageProviderError && error.blocked);
});
