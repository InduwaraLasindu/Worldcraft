// Run only on a hosted runner; no native engine build.
import { cp, mkdir, writeFile } from 'node:fs/promises';
import { resolve } from 'node:path';
import { createHash } from 'node:crypto';
import assert from 'node:assert/strict';

const output = resolve('_site');
await mkdir(output, { recursive: true });
await cp(resolve('website'), output, { recursive: true, filter: path => !path.endsWith('README.md') });
await mkdir(resolve(output, 'assets'), { recursive: true });
const release = 'https://github.com/InduwaraLasindu/Worldcraft/releases/download/v0.2.0-alpha.18/';
const captures = {
  "alpine.png": {
    "sha256": "d926f1197aa54d3bb5f014e4224bb463b7dd10646f278c23a3c60c24991abdae",
    "size": 489269
  },
  "estuary.png": {
    "sha256": "fdd81cd0192cba001a74be6c2d7e5317aacaac734e4692de084981f293016b3f",
    "size": 610967
  },
  "regional.png": {
    "sha256": "5340bf894cbc1d1839e39c7619e7ac143027bf6ff514f2184b87cadb582088b3",
    "size": 694019
  },
  "river.png": {
    "sha256": "5408e081a4685b533b24c659a8a68c76dbb14757e5463f86e8316a85c1bb01d9",
    "size": 755632
  },
  "woodland-traced.png": {
    "sha256": "63e9c4af0377deb32c43570aa4228f76dbeec2df6fbcc011396185309f167894",
    "size": 527730
  },
  "woodland.png": {
    "sha256": "35f855e24cd75dc76592de4d3f3326aa2d8ea84f8348b059c6a7dd8ac7c042d6",
    "size": 886287
  }
};
for (const [name, expected] of Object.entries(captures)) {
  const response = await fetch(release + name, { signal: AbortSignal.timeout(60000) });
  assert(response.ok, 'Release capture download failed: ' + name + ' (' + response.status + ')');
  const bytes = Buffer.from(await response.arrayBuffer());
  assert.equal(bytes.length, expected.size, 'Release capture size: ' + name);
  assert.equal(createHash('sha256').update(bytes).digest('hex'), expected.sha256, 'Release capture checksum: ' + name);
  assert.equal(bytes.subarray(1, 4).toString(), 'PNG', 'Release capture format: ' + name);
  await writeFile(resolve(output, 'assets', name), bytes);
}
console.log('Static site packaged with six verified release captures at ' + output);
