// Run: node --test scripts/ci-retry-ios.test.mjs
// The fixtures are real GitHub API responses of this repository's CI runs, trimmed to the fields around the decision.
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { test } from 'node:test';
import { decide, MACOS_JOB, MAX_ATTEMPTS } from './ci-retry-ios.mjs';

const load = (name) => {
  const saved = JSON.parse(readFileSync(new URL(`./ci-retry-ios-fixtures/${name}.json`, import.meta.url), 'utf8'));
  return { ...saved, attempt: saved.run.run_attempt, currentHead: saved.run.head_sha };
};
const refuses = (input, reason) => {
  const result = decide(input);
  assert.equal(result.retry, false);
  assert.match(result.reason, reason);
};

for (const name of ['no-runner-pull-request', 'no-runner-main']) {
  test(`${name}: retried`, () => assert.equal(decide(load(name)).retry, true));
}

test('superseded while the macOS job was queued: same job shape, not retried', () => {
  const input = load('superseded-while-queued');
  const macos = input.jobs.find((job) => job.name === MACOS_JOB);
  assert.deepEqual([macos.conclusion, macos.runner_id, macos.steps.length], ['cancelled', 0, 0]);
  refuses(input, /ended as cancelled/);
  // The annotation alone must stop it too, whatever the run conclusion is.
  refuses({ ...input, run: { ...input.run, conclusion: 'failure' } }, /another reason/);
});

test('real iOS test failure: not retried', () => refuses(load('ios-tests-failed'), /macOS job ran/));
test('failed secret scan: not retried', () => refuses(load('secret-scan-failed'), /Secret scan/));

test('no runner, but another job really failed: not retried', () => {
  const input = load('no-runner-main');
  input.jobs.find((job) => job.name.startsWith('Android')).conclusion = 'failure';
  refuses(input, /Android/);
});

test('outdated commit or closed pull request: not retried', () => {
  refuses({ ...load('no-runner-main'), currentHead: '0'.repeat(40) }, /outdated/);
  refuses({ ...load('no-runner-pull-request'), currentHead: null }, /outdated/);
});

test('someone already re-ran it: not retried', () => {
  const input = load('no-runner-main');
  refuses({ ...input, run: { ...input.run, run_attempt: 2, status: 'queued', conclusion: null } }, /newer attempt/);
});

test('stops at the attempt cap', () => {
  const at = (attempt) => {
    const input = load('no-runner-main');
    return { ...input, attempt, run: { ...input.run, run_attempt: attempt } };
  };
  assert.equal(decide(at(MAX_ATTEMPTS - 1)).retry, true);
  refuses(at(MAX_ATTEMPTS), /giving up/);
});
