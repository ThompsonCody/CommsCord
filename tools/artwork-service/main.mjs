import { openAiImages } from './openai.mjs';
import { createArtworkServer } from './server.mjs';

const env = process.env;
const host = env.ARTWORK_BIND_HOST ?? '127.0.0.1';
const port = Number(env.ARTWORK_PORT ?? 8787);
const server = await createArtworkServer({
  provider: openAiImages({ apiKey: env.OPENAI_API_KEY, model: env.OPENAI_IMAGE_MODEL }),
  publicOrigin: env.ARTWORK_PUBLIC_ORIGIN,
  directory: env.ARTWORK_IMAGE_DIR ?? './data',
  maxPerHour: Number(env.ARTWORK_MAX_PER_HOUR ?? 60),
  maxRendersPerDay: Number(env.ARTWORK_RENDERS_PER_DAY ?? 30),
});

server.listen(port, host, () => console.log(`CommsCord artwork service listening on ${host}:${port}`));
