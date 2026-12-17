from pathlib import Path
import subprocess as sp,hashlib
base=Path(__file__).resolve().parents[1]
dest=base/'r8.jar'
expected='4733945987ee0a840fafc34080b135259e01678412e07212b23f706334290294'
def valid(p):return p.is_file() and hashlib.sha256(p.read_bytes()).hexdigest()==expected
if valid(dest):raise SystemExit(0)
if dest.exists():raise SystemExit('Existing r8.jar SHA-256 differs. Check the existing file.')
tmp=base/'r8-8.5.35.part'
sp.run(['curl','-fL','--retry','2','https://dl.google.com/dl/android/maven2/com/android/tools/r8/8.5.35/r8-8.5.35.jar','-o',str(tmp)],check=True)
if not valid(tmp):raise SystemExit('R8 SHA-256 mismatch')
tmp.rename(dest)
