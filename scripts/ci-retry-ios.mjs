#!/usr/bin/env node
// Decides whether a finished CI run failed only because GitHub had no macOS runner for the iOS job, and if so
// re-runs its failed jobs. Called by .github/workflows/retry-ios.yml.
//
// The signal is the job's "not acquired" annotation. "Cancelled, no runner, no steps" is not enough: a run
// superseded by a newer push while its macOS job was still queued looks exactly the same (run 50177194422).
//
// Fail-safe: any other failed job, a missing signal, an outdated commit, a newer attempt or the attempt cap
// means no re-run. A failing API call throws, so the workflow run goes red instead of hiding it.
//
// Usage: REPO=<owner/repo> RUN_ID=<id> RUN_ATTEMPT=<n> node scripts/ci-retry-ios.mjs [--dry-run]
// Tests: node --test scripts/ci-retry-ios.test.mjs (saved API responses in scripts/ci-retry-ios-fixtures/).
import { execFileSync } from 'node:child_process';
import { pathToFileURL } from 'node:url';

// Job names in .github/workflows/ci.yml. If one is renamed there, nothing is retried until this list follows.
export const MACOS_JOB = 'iOS tests and app build (macOS)';
const MIRROR_JOBS = ['iOS shared tests', 'iOS app build'];
const NOT_ACQUIRED = 'The job was not acquired by Runner of type hosted';
export const MAX_ATTEMPTS = 4;

/**
 * run, jobs and annotations (of the macOS job) are GitHub API objects; attempt is the attempt that finished;
 * currentHead is the commit the PR or branch points at now, or null when the PR is closed.
 */
export function decide({ run, attempt, jobs, annotations, currentHead }) {
  const no = (reason) => ({ retry: false, reason });
  if (run.status !== 'completed' || run.run_attempt !== attempt) return no('a newer attempt already exists');
  if (run.conclusion !== 'failure') return no(`the run ended as ${run.conclusion}`);

  const macos = jobs.find((job) => job.name === MACOS_JOB);
  if (!macos) return no(`no job named "${MACOS_JOB}"`);
  const otherFailures = jobs.filter((job) =>
    job !== macos && !MIRROR_JOBS.includes(job.name) && !['success', 'skipped'].includes(job.conclusion));
  if (otherFailures.length) return no(`other jobs did not pass: ${otherFailures.map((job) => job.name).join(', ')}`);
  if (macos.conclusion !== 'cancelled' || macos.steps.length > 0) return no(`the macOS job ran (${macos.conclusion})`);
  if (!annotations.some((a) => a.message.startsWith(NOT_ACQUIRED))) {
    return no('the macOS job was cancelled for another reason than a missing runner');
  }

  if (currentHead !== run.head_sha) return no('the commit is outdated or its pull request is closed');
  if (attempt >= MAX_ATTEMPTS) return no(`attempt ${attempt} of ${MAX_ATTEMPTS}: giving up, re-run it by hand later`);
  return { retry: true, reason: `no macOS runner on attempt ${attempt} of ${MAX_ATTEMPTS}` };
}

const gh = (...args) => execFileSync('gh', args, { encoding: 'utf8' });
const api = (path, ...args) => JSON.parse(gh('api', '--method', 'GET', path, ...args));

function readCurrentHead(repo, run) {
  if (run.event !== 'pull_request') return api(`repos/${repo}/git/ref/heads/${run.head_branch}`).object.sha;
  const head = `${run.head_repository?.owner.login}:${run.head_branch}`;
  return api(`repos/${repo}/pulls`, '-f', 'state=open', '-f', `head=${head}`)[0]?.head.sha ?? null;
}

function main() {
  const { REPO: repo, RUN_ID: runId } = process.env;
  const attempt = Number(process.env.RUN_ATTEMPT);
  if (!repo || !/^\d+$/.test(runId ?? '') || !Number.isInteger(attempt) || attempt < 1) {
    throw new Error('REPO, RUN_ID and RUN_ATTEMPT are required');
  }
  const run = api(`repos/${repo}/actions/runs/${runId}`);
  const { jobs } = api(`repos/${repo}/actions/runs/${runId}/attempts/${attempt}/jobs`, '-F', 'per_page=100');
  const macos = jobs.find((job) => job.name === MACOS_JOB);
  const annotations = macos ? api(`repos/${repo}/check-runs/${macos.id}/annotations`) : [];

  const { retry, reason } = decide({ run, attempt, jobs, annotations, currentHead: readCurrentHead(repo, run) });
  console.log(`${retry ? '::notice::Re-running the failed jobs' : 'Not re-running'} of run ${runId}: ${reason}.`);
  if (retry && !process.argv.includes('--dry-run')) gh('run', 'rerun', runId, '--failed', '--repo', repo);
}

if (process.argv[1] && import.meta.url === pathToFileURL(process.argv[1]).href) main();
