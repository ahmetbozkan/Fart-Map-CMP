// Generates the bundled fart sounds as small mono 16-bit WAV files: the three free starter sounds (STORY-01-05-04)
// and the nine paid launch sounds (STORY-01-06-01, backend/catalog/launch-catalog.json). Procedural and seeded per
// clip, so the output is reproducible (adding a clip never changes the others) and has no licensing question. They
// are placeholders until produced clips replace them (planning/OwnerTodo.md F). Run: bash scripts/generate-sounds.sh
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
  // Paid launch sounds.
  sound_trumpet_solo: { seed: 41, seconds: 1.1, from: 260, to: 330, wobble: 0.05, noise: 0.06, lowpass: 3600,
    flutter: 6, gaps: [] },
  sound_motorboat: { seed: 43, seconds: 1.5, from: 70, to: 62, wobble: 0.08, noise: 0.2, lowpass: 1200,
    flutter: 22, gaps: [] },
  sound_sad_balloon: { seed: 47, seconds: 1.7, from: 420, to: 150, wobble: 0.1, noise: 0.08, lowpass: 2800,
    flutter: 0, gaps: [] },
  sound_startled_duck: { seed: 53, seconds: 0.6, from: 300, to: 220, wobble: 0.18, noise: 0.1, lowpass: 3000,
    flutter: 0, gaps: [[0.28, 0.38], [0.6, 0.68]] },
  sound_drumroll: { seed: 59, seconds: 1.6, from: 85, to: 120, wobble: 0.12, noise: 0.25, lowpass: 1400,
    flutter: 14, gaps: [[0.82, 0.88]] },
  sound_bathtub_bubbles: { seed: 61, seconds: 1.3, from: 140, to: 190, wobble: 0.3, noise: 0.15, lowpass: 1800,
    flutter: 0, gaps: [[0.18, 0.24], [0.4, 0.47], [0.63, 0.7]] },
  sound_squeaky_chair: { seed: 67, seconds: 0.8, from: 620, to: 480, wobble: 0.08, noise: 0.04, lowpass: 4200,
    flutter: 3, gaps: [] },
  sound_foghorn: { seed: 71, seconds: 1.8, from: 52, to: 48, wobble: 0.04, noise: 0.12, lowpass: 700,
    flutter: 0, gaps: [] },
  sound_rapid_fire: { seed: 73, seconds: 1.2, from: 110, to: 95, wobble: 0.1, noise: 0.2, lowpass: 1600,
    flutter: 0, gaps: [[0.12, 0.2], [0.3, 0.38], [0.48, 0.56], [0.66, 0.74]] },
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
