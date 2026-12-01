import { test } from 'node:test';
import assert from 'node:assert/strict';
import { spawnSync } from 'node:child_process';
import { fileURLToPath } from 'node:url';

const entry = fileURLToPath(new URL('../../check-release-evidence.mjs', import.meta.url));
test('evidence entry refuses non-main and malformed identity before any API access', () => {
  const valid = { GITHUB_EVENT_NAME: 'push', GITHUB_REF: 'refs/heads/main',
    GITHUB_REPOSITORY: 'WebSign-Dev/sillbeam-phpstorm', GITHUB_SHA: 'a'.repeat(40) };
  for (const patch of [{ GITHUB_EVENT_NAME: 'pull_request' }, { GITHUB_REF: 'refs/heads/dev' },
    { GITHUB_REPOSITORY: 'not/a/repository' }, { GITHUB_SHA: 'not-a-commit' }]) {
    const result = spawnSync(process.execPath, [entry], { encoding: 'utf8', env: { ...process.env, ...valid, ...patch } });
    assert.notEqual(result.status, 0);
    assert.match(result.stderr, /only checked in a main push|Missing GitHub repository or commit identity/);
  }
});
