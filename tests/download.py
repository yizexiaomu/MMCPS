"""Fetch pinned, unmodified game archives from the release URLs listed in this source package."""
from pathlib import Path
import sys,subprocess as sp,json,hashlib
root=Path(__file__).resolve().parents[1]
kind=sys.argv[1] if len(sys.argv)>1 else 'server'
if kind not in ('server','desktop'):raise SystemExit('download.py server|desktop [160.8|all|version ...]')
pins=json.loads((root/(kind+'s.json')).read_text('utf8'))
where=root/('jars' if kind=='server' else 'desktops')
where.mkdir(exist_ok=True)
for v in (list(pins) if 'all' in sys.argv[2:] else sys.argv[2:] or ['160.8']):
 a=pins[v]
 f=where/(v+'.jar');partial=where/(v+'.part')
 def matches(path):return path.is_file() and hashlib.sha256(path.read_bytes()).hexdigest()==a['sha256']
 if matches(f):continue
 if f.exists():raise SystemExit('Different archive already exists: '+str(f))
 sp.run(['curl','-fL','--retry','2',a['url'],'-o',str(partial)],check=True)
 if not matches(partial):raise SystemExit('SHA-256 mismatch '+v)
 partial.rename(f)
 print('OK',kind,v)
