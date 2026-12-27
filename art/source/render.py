#!/usr/bin/env python3
"""Draws, fits and checks the avatars in comic.py. Needs Python 3.8+ and Chrome; no packages.

  python art/source/render.py                      check every avatar, change nothing
  python art/source/render.py <id> [<id> ...]      fit these to the pin circle and make a review picture
  python art/source/render.py --approve <id> ...   copy the approved drawings to art/masters/avatars/
  python art/source/render.py --export [<id> ...]  turn the masters (all, or these) into the app's 384 px WebP images

Output goes to art/inbox/render/ (git-ignored). Set CHROME if the browser isn't found.
"""
import base64, json, os, re, shutil, subprocess, sys
from pathlib import Path
HERE = Path(__file__).resolve().parent
OUT, MASTERS, FITS = HERE.parent / 'inbox/render', HERE.parent / 'masters/avatars', HERE / 'fits.json'
sys.dont_write_bytecode = True
sys.path.insert(0, str(HERE))
import comic

APP = HERE.parents[1] / 'shared/src/commonMain/composeResources/drawable'
LIMIT, TARGET, RAW = 409.6, 404, .7   # 80 % circle, size we aim for, scale used while measuring
RINGS = ['#5BE4FF', '#7CFF3A', '#E9FF4A', '#FFA530', '#FF3B6B']
DRAW = dict(comic.ORDER)
MEASURE = '''(async()=>{let out='';for(const n in S){const i=new Image();i.src='data:image/svg+xml,'+encodeURIComponent(S[n]);await i.decode();
const c=document.createElement('canvas');c.width=c.height=1024;const x=c.getContext('2d');x.drawImage(i,0,0);const d=x.getImageData(0,0,1024,1024).data;
let P=[],e=0,m0=0;for(let q=0;q<1024;q++)for(let p=0;p<1024;p++)if(d[(q*1024+p)*4+3]>40){m0=Math.max(m0,Math.hypot(p-512,q-512));if(p<2||q<2||p>1021||q>1021)e++;if(p%3==0&&q%3==0)P.push([p,q])}
const far=(a,b)=>{let m=0,w;for(const v of P){const r=Math.hypot(v[0]-a,v[1]-b);if(r>m){m=r;w=v}}return[m,w]};
let a=512,b=512;for(let k=1;k<400;k++){const w=far(a,b)[1];a+=(w[0]-a)/(k+1);b+=(w[1]-b)/(k+1)}
out+='FIT '+[n,m0,far(a,b)[0],a,b,e].join(' ')+'\\n'}document.getElementById('o').textContent=out+'DONE'})()'''

EXPORT = '''(async()=>{let out='';for(const n in S){const i=new Image();i.src='data:image/svg+xml,'+encodeURIComponent(S[n]);await i.decode();
const c=document.createElement('canvas');c.width=c.height=384;c.getContext('2d').drawImage(i,0,0,384,384);
out+='WEBP '+n+' '+c.toDataURL('image/webp',.9)+'\\n'}document.getElementById('o').textContent=out})()'''


def chrome():
    names = [os.environ.get('CHROME'), shutil.which('google-chrome'), shutil.which('chromium'), shutil.which('chrome'),
             '/Applications/Google Chrome.app/Contents/MacOS/Google Chrome',
             'C:/Program Files/Google/Chrome/Application/chrome.exe', 'C:/Program Files (x86)/Google/Chrome/Application/chrome.exe']
    for n in names:
        if n and Path(n).exists():
            return n
    sys.exit('Chrome not found. Set the CHROME environment variable to its path.')


def run(*args):
    base = [chrome(), '--headless', '--disable-gpu', '--hide-scrollbars']
    return subprocess.run(base + list(args), capture_output=True, text=True, encoding='utf-8', timeout=100).stdout


def measure(svgs):
    """id -> (largest distance from the canvas center, enclosing radius, its center x and y, pixels on the canvas edge)"""
    page = OUT / 'measure.html'
    page.write_text('<pre id=o></pre><script>const S=' + json.dumps(svgs).replace('</', '<\\/') + ';' + MEASURE + '</script>', encoding='utf-8')
    dom = run('--virtual-time-budget=60000', '--dump-dom', page.as_uri())
    got = {l[1]: [float(v) for v in l[2:]] for l in (x.split() for x in re.findall(r'FIT avatar_[^<\n]+', dom))}
    if set(got) != set(svgs):
        sys.exit(f'Could not measure: {sorted(set(svgs) - set(got))}')
    return got


def svg(i):
    return DRAW[i]().svg()


def fit(ids):
    for i in ids:
        comic.FITS.pop(DRAW[i]().n, None)          # measure at RAW scale
    for i, (_, r, x, y, edge) in measure({i: svg(i) for i in ids}).items():
        if edge:
            sys.exit(f'{i}: the drawing runs off the canvas. Move its parts closer to the center (512, 512).')
        z = TARGET / (r / RAW)
        comic.FITS[DRAW[i]().n] = [round(z, 4), round((512 - x) / RAW * z, 1), round((512 - y) / RAW * z, 1)]
    FITS.write_bytes((json.dumps(comic.FITS) + '\n').encode())


def check(ids):
    ok, svgs = True, {i: svg(i) for i in ids}
    for i, (far, *_ , edge) in measure(svgs).items():
        bad = []
        if far > LIMIT: bad.append(f'outside the circle ({far:.0f} of {LIMIT})')
        if edge: bad.append('touches the canvas edge')
        if re.search(r'<text|<image|href=|Gradient', svgs[i]): bad.append('contains text, an image, a link or a gradient')
        if comic.GAS not in svgs[i]: bad.append('has no green gas')
        master = MASTERS / f'{i}.svg'
        state = 'not approved yet' if not master.exists() else 'same as master' if master.read_text(encoding='utf-8') == svgs[i] else 'DIFFERS from master'
        print(f'{"FAIL" if bad else "ok  "} {i}: radius {far:.0f}, {state}{"; " + "; ".join(bad) if bad else ""}')
        ok = ok and not bad
    return ok


def review(ids):
    """Large view, 46 dp pins in all five rings, then the whole set for comparison."""
    for i in DRAW: (OUT / f'{i}.svg').write_text(svg(i), encoding='utf-8')
    img = lambda i, px: f'<img src="{i}.svg" width={px} height={px} style="background:#1A211A">'
    pin = lambda i, c: f'<div style="flex:none;width:46px;height:46px;box-sizing:border-box;border:3px solid {c};border-radius:50%;background:#121512;display:grid;place-items:center;overflow:hidden"><img src="{i}.svg" width=40 height=40></div>'
    cols = min(len(ids), 4); big = 1508 // max(cols, 2) - 16
    rows, pins, sets = -(-len(ids) // cols), -(-len(ids) // 4), -(-len(DRAW) // 10)
    html = ('<body style="margin:0;background:#0B0E0B;width:1540px">'
            f'<div style="display:flex;flex-wrap:wrap;gap:16px;padding:16px">{"".join(img(i, big) for i in ids)}</div>'
            f'<div style="display:grid;grid-template-columns:repeat(20,46px);gap:14px 28px;padding:8px 20px">{"".join(pin(i, c) for i in ids for c in RINGS)}</div>'
            f'<div style="display:flex;flex-wrap:wrap;gap:12px;padding:16px">{"".join(img(i, 139) for i in DRAW)}</div>')
    (OUT / 'review.html').write_text(html, encoding='utf-8')
    png = OUT / 'review.png'; png.unlink(missing_ok=True)
    h = rows * (big + 16) + 16 + pins * 60 + 16 + sets * 151 + 32
    run('--force-device-scale-factor=2', f'--window-size=1540,{h}', f'--screenshot={png}', (OUT / 'review.html').as_uri())
    if not png.exists(): sys.exit('Chrome made no picture.')
    print('review picture:', png)


def export(ids):
    """The masters as 384 px transparent WebP, quality 90, straight from the vector art."""
    masters = {i: (MASTERS / f'{i}.svg').read_text(encoding='utf-8') for i in ids}
    page = OUT / 'export.html'
    page.write_text('<pre id=o></pre><script>const S=' + json.dumps(masters).replace('</', '<\\/') + ';' + EXPORT + '</script>', encoding='utf-8')
    dom = run('--virtual-time-budget=60000', '--dump-dom', page.as_uri())
    got = dict(re.findall(r'WEBP (avatar_\w+) data:image/webp;base64,([A-Za-z0-9+/=]+)', dom))
    if set(got) != set(ids): sys.exit(f'Could not export: {sorted(set(ids) - set(got))}')
    for i, data in got.items():
        raw = base64.b64decode(data); (APP / f'{i}.webp').write_bytes(raw)
        print(f'exported {i}.webp: {len(raw) / 1024:.0f} KB')
    return 0


def main(args):
    if '--export' in args:
        ids = [a for a in args if a != '--export'] or [p.stem for p in sorted(MASTERS.glob('avatar_*.svg'))]
        missing = [i for i in ids if not (MASTERS / f'{i}.svg').exists()]
        if missing: sys.exit(f'No approved master for: {missing}')
        OUT.mkdir(parents=True, exist_ok=True)
        return export(ids)
    approve = '--approve' in args
    ids = [a for a in args if a != '--approve']
    unknown = [i for i in ids if i not in DRAW]
    if unknown: sys.exit(f'Unknown id: {unknown}. Add it to ORDER in comic.py.')
    if approve and not ids: sys.exit('Name the approved ids.')
    keys = [f().n for f in DRAW.values()]
    if len(set(keys)) != len(keys): sys.exit(f'Two characters share a key in Art(...): {keys}')
    OUT.mkdir(parents=True, exist_ok=True)
    if ids and not approve: fit(ids)
    ok = check(ids or list(DRAW))
    if approve and ok:
        for i in ids: (MASTERS / f'{i}.svg').write_bytes(svg(i).encode()); print('saved', MASTERS / f'{i}.svg')
    elif ids: review(ids)
    return 0 if ok else 1


if __name__ == '__main__':
    sys.exit(main(sys.argv[1:]))
