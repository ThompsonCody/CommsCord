const apiBase = 'https://api.openai.com/v1';
const imageSettings = { size: '1024x1024', quality: 'low', output_format: 'jpeg' };

export class ImageProviderError extends Error {
  constructor(blocked = false) {
    super('Image provider request failed');
    this.blocked = blocked;
  }
}

export function openAiImages({ apiKey, model = 'gpt-image-2.6-flare', fetcher = fetch }) {
  if (!apiKey) throw new Error('Set OPENAI_API_KEY');

  async function request(path, body, timeout) {
    const headers = { Authorization: `Bearer ${apiKey}` };
    if (typeof body === 'string') headers['Content-Type'] = 'application/json';
    const response = await fetcher(`${apiBase}${path}`, {
      method: 'POST', headers, body, redirect: 'error', signal: AbortSignal.timeout(timeout),
    });
    const result = await response.json();
    if (!response.ok) {
      const code = result?.error?.code;
      throw new ImageProviderError(
        code === 'content_policy_violation' || code === 'moderation_blocked' || code === 'image_content_policy_violation',
      );
    }
    return result;
  }

  function imageBytes(result) {
    const encoded = result?.data?.[0]?.b64_json;
    if (typeof encoded !== 'string' || !encoded.length || encoded.length > 16_000_000) throw new ImageProviderError();
    return Buffer.from(encoded, 'base64');
  }

  return {
    async flagged(input) {
      const media = typeof input === 'string' ? input : [{
        type: 'image_url',
        image_url: { url: `data:image/jpeg;base64,${input.toString('base64')}` },
      }];
      const result = await request('/moderations', JSON.stringify({ model: 'omni-moderation-latest', input: media }), 15_000);
      const flagged = result?.results?.[0]?.flagged;
      if (typeof flagged !== 'boolean') throw new ImageProviderError();
      return flagged;
    },
    async generate(prompt) {
      const body = JSON.stringify({ model, ...imageSettings, moderation: 'auto', n: 1, prompt });
      return imageBytes(await request('/images/generations', body, 125_000));
    },
    async edit(image, prompt) {
      const form = new FormData();
      for (const [name, value] of Object.entries({ model, ...imageSettings, prompt })) form.set(name, value);
      form.set('image', new Blob([image], { type: 'image/jpeg' }), 'car.jpg');
      return imageBytes(await request('/images/edits', form, 125_000));
    },
  };
}
