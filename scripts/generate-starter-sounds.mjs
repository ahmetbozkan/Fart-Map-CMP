// Generates the three free starter fart sounds (STORY-01-05-04) as small mono 16-bit WAV files.
// Procedural and seeded, so the output is reproducible and has no licensing question. They are placeholders until
// produced clips replace them (planning/OwnerTodo.md). Run: bash scripts/generate-starter-sounds.sh
import { mkdirSync, writeFileSync } from 'node:fs';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';

const RATE = 22050;
const OUT = join(dirname(fileURLToPath(import.meta.url)), '..', 'shared', 'src', 'commonMain', 'composeResources',
  'files', 'sounds');

// Each clip: duration (s), pitch from/to (Hz), pitch wobble, breath noise, output low-pass (Hz), flutter (AM, Hz),
// and optional silent gaps (fractions of the clip) for the stuttering ones.
const CLIPS = {
  sound_free_classic: { seed: 11, seconds: 0.9, from: 95, to: 68, wobble: 0.14, noise: 0.18, lowpass: 1600,
    flutter: 0, gaps: [] },
  sound_free_squeak: { seed: 23, seconds: 0.55, from: 380, to: 540, wobble: 0.06, noise: 0.05, lowpass: 3200,
    flutter: 0, gaps: [] },
  sound_free_thunder: { seed: 37, seconds: 1.6, from: 58, to: 44, wobble: 0.2, noise: 0.32, lowpass: 900,
    flutter: 9, gaps: [[0.31, 0.36], [0.62, 0.66]] },
};

function mulberry32(seed) {
  let a = seed >>> 0;
  return () => {
    a = (a + 0x6d2b79f5) >>> 0;
    let t = a;
    t = Math.imul(t ^ (t >>> 15), t | 1);
    t ^= t + Math.imul(t ^ (t >>> 7), t | 61);
    return ((t ^ (t >>> 14)) >>> 0) / 4294967296;
  };
}

function synth(clip) {
  const rand = mulberry32(clip.seed);
  const n = Math.round(clip.seconds * RATE);
  const out = new Float64Array(n);
  let phase = 0;
  let drift = 0; // smoothed random walk for the pitch wobble
  let breath = 0; // low-passed noise
  let lp = 0;
  const lpCoef = 1 - Math.exp((-2 * Math.PI * clip.lowpass) / RATE);
  const attack = 0.02 * RATE;
  const release = 0.15 * RATE;
  for (let i = 0; i < n; i++) {
    const t = i / n;
    drift += (rand() * 2 - 1) * 0.02;
    drift *= 0.995;
    const freq = (clip.from + (clip.to - clip.from) * t) * (1 + clip.wobble * Math.tanh(drift * 4));
    phase += (2 * Math.PI * freq) / RATE;
    // A soft-clipped sine plus a little saw: the buzzy, flappy core.
    const saw = ((phase / (2 * Math.PI)) % 1) * 2 - 1;
    const voice = Math.tanh(3 * Math.sin(phase)) * 0.8 + saw * 0.2;
    breath += ((rand() * 2 - 1) - breath) * 0.08;
    let sample = voice * (1 - clip.noise) + breath * clip.noise * 3;
    if (clip.flutter > 0) sample *= 0.6 + 0.4 * Math.abs(Math.sin(Math.PI * clip.flutter * (i / RATE)));
    let env = Math.min(1, i / attack, (n - i) / release);
    for (const [start, end] of clip.gaps) {
      const s = start * n, e = end * n, edge = 0.01 * RATE;
      if (i > s - edge && i < e + edge) env *= Math.min(1, Math.max(0, Math.abs(i - (s + e) / 2) - (e - s) / 2) / edge);
    }
    lp += (sample * env - lp) * lpCoef;
    out[i] = lp;
  }
  const peak = out.reduce((m, v) => Math.max(m, Math.abs(v)), 0) || 1;
  const gain = 0.7 / peak; // about -3 dBFS
  return out.map(v => v * gain);
}

function wav(samples) {
  const data = Buffer.alloc(samples.length * 2);
  samples.forEach((v, i) => data.writeInt16LE(Math.round(Math.max(-1, Math.min(1, v)) * 32767), i * 2));
  const header = Buffer.alloc(44);
  header.write('RIFF', 0);
  header.writeUInt32LE(36 + data.length, 4);
  header.write('WAVE', 8);
  header.write('fmt ', 12);
  header.writeUInt32LE(16, 16);
  header.writeUInt16LE(1, 20); // PCM
  header.writeUInt16LE(1, 22); // mono
  header.writeUInt32LE(RATE, 24);
  header.writeUInt32LE(RATE * 2, 28);
  header.writeUInt16LE(2, 32);
  header.writeUInt16LE(16, 34);
  header.write('data', 36);
  header.writeUInt32LE(data.length, 40);
  return Buffer.concat([header, data]);
}

mkdirSync(OUT, { recursive: true });
for (const [id, clip] of Object.entries(CLIPS)) {
  const file = join(OUT, `${id}.wav`);
  writeFileSync(file, wav(synth(clip)));
  console.log(`wrote ${file}`);
}
