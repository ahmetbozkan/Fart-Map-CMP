# Two passes: measure each drawing's smallest enclosing circle, then scale and center it into the 80% circle
D="$(pwd -W)"; C="/c/Program Files/Google/Chrome/Application/chrome.exe"
measure(){ "$C" --headless --disable-gpu --virtual-time-budget=30000 --dump-dom "file:///$D/fit.html" 2>/dev/null | grep -o "FIT avatar_.*" | sed 's/<.*//'; }
echo '{}' > fits.json; python comic.py; measure > m1.txt
python - <<'P'
import json,re
src=open('comic.py').read(); ids={}
for item,fn in re.findall(r"\('(avatar_\w+)',(\w+)\)",src): ids[item]=re.search(r"def "+fn+r"\(\):\n    a=Art\('(\w+)'",src)[1]
f={}
for l in open('m1.txt'):
    _,n,m0,r,x,y,edge,al=l.split(); r=float(r)/.7; z=404/r; f[ids[n]]=(round(z,4),round((512-float(x))/.7*z,1),round((512-float(y))/.7*z,1))
    if int(edge): print('CLIPPED',n,edge)
json.dump(f,open('fits.json','w'))
P
python comic.py; measure
"$C" --headless --disable-gpu --hide-scrollbars --force-device-scale-factor=2 --window-size=1540,${1:-1360} --screenshot="$D/review.png" "file:///$D/review.html" 2>/dev/null
