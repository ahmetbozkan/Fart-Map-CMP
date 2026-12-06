#!/usr/bin/env node
// SessionStart: print a compact orientation (branch, dirty files, platform, epic status) into context.
// Epic status comes from docs/breakdown/graph.json (edges) and each epic.md "| Status | … |" row.
// It stays small on purpose: this text is re-read on every turn of every session.
import { readFileSync, readdirSync, existsSync } from 'node:fs';
import { spawnSync } from 'node:child_process';
import path from 'node:path';

const dir = process.env.CLAUDE_PROJECT_DIR || process.cwd();
const git = (...a) => (spawnSync('git', a, { cwd: dir, encoding: 'utf8' }).stdout || '').trim();

const branch = git('rev-parse', '--abbrev-ref', 'HEAD') || 'unknown';
const dirty = git('status', '--short').split('\n').filter(Boolean);

function epicStatus() {
  const root = path.join(dir, 'docs', 'breakdown');
  try {
    const graph = JSON.parse(readFileSync(path.join(root, 'graph.json'), 'utf8'));
    const folders = existsSync(path.join(root, 'epics')) ? readdirSync(path.join(root, 'epics')) : [];
    const status = {};
    for (const c of graph.chunks) {
      const folder = folders.find((f) => f.replace(/^\d+-/, '') === c.id);
      let s = 'Not started';
      if (folder) {
        const md = readFileSync(path.join(root, 'epics', folder, 'epic.md'), 'utf8');
        const m = md.match(/^\|\s*Status\s*\|\s*([^|]+?)\s*\|/m);
        if (m) s = m[1];
      }
      status[c.id] = s;
    }
    const done = (id) => /^done/i.test(status[id] || '');
    const active = graph.chunks.filter((c) => !done(c.id) && !/^not started/i.test(status[c.id]));
    const ready = graph.chunks.filter((c) => /^not started/i.test(status[c.id]) && c.dependsOn.every(done));
    const total = graph.chunks.length;
    const doneCount = graph.chunks.filter((c) => done(c.id)).length;
    const fmt = (c) => `${c.id} (${c.area}, ${c.size})`;
    return [
      `[fart-map] epics done: ${doneCount}/${total} (docs/breakdown/OVERVIEW.md; start one with /epic <id>)`,
      active.length ? `[fart-map] in progress: ${active.map((c) => `${c.id} [${status[c.id]}]`).join(', ')}` : '',
      `[fart-map] ready to start: ${ready.length ? ready.map(fmt).join(', ') : 'none'}`,
    ].filter(Boolean);
  } catch (e) {
    return [`[fart-map] epic status unavailable (${e.message}); see docs/breakdown/OVERVIEW.md`];
  }
}

const lines = [
  `[fart-map] branch: ${branch}${branch === 'main' ? ' (create a feature branch before changing code)' : ''}`,
  `[fart-map] uncommitted files: ${dirty.length}${dirty.length ? ' -> ' + dirty.slice(0, 8).join(', ') + (dirty.length > 8 ? ', ...' : '') : ''}`,
  `[fart-map] platform: ${process.platform === 'darwin' ? 'macOS (iOS builds available)' : process.platform + ' (iOS verified by CI only)'}`,
  ...epicStatus(),
];
process.stdout.write(lines.join('\n') + '\n');
