"""Verify the real engine's Java-mod minimum and our manifest for every downloaded build."""
from abi import base,engines
import concurrent.futures,subprocess as sp,re,zipfile,sys,hashlib,json
sys.path.insert(0,str(base))
from versions import artifact
metadata=base/'servers.json' if (base/'servers.json').exists() else base.parent/'universal/servers.json'
checksums=json.loads(metadata.read_text(encoding='utf-8-sig'))
def check(v):
 jar=engines/(v+'.jar')
 assert hashlib.sha256(jar.read_bytes()).hexdigest()==checksums[v]['sha256'],v
 with zipfile.ZipFile(jar) as z:
  old=b'research.multiplayer' in z.read('mindustry/ui/dialogs/ResearchDialog.class')
  assert not old or int(v.split('.')[0])<147,v
 text=sp.check_output(['javap','-J-Duser.language=en','-c','-p','-cp',str(jar),'mindustry.mod.Mods'],encoding='utf8',errors='replace')
 floor=int(re.search(r'ModMeta\.getMinMajor:\(\)I\s+\d+:\s+(?:sipush|bipush)\s+(\d+)',text)[1])
 with zipfile.ZipFile(base/'build'/artifact(v)) as z:
  manifest=z.read('mod.hjson').decode()
  declared=int(re.search(r'(?m)^minGameVersion:\s*(\d+)',manifest)[1])
 assert floor<=declared<=int(v.split('.')[0]),(v,floor,declared)
 return v,floor,declared,artifact(v),'legacy-gate' if old else '-'
if __name__=='__main__':
 cases=sys.argv[1:] or list(checksums)
 with concurrent.futures.ThreadPoolExecutor(4) as pool:
  print('version  engine-minimum  declared-minimum  package  native-research-gate')
  for row in pool.map(check,cases):print(*row,flush=True)
 print('PASS',len(cases),'manifests, archives and Java loader thresholds')
