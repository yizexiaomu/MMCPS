from pathlib import Path
import json,hashlib, zipfile, subprocess as sp, tempfile, sys,os
root=Path(__file__).resolve().parent
os.chdir(root)
jar=Path(os.environ.get('GAME_JAR',root/'jars/160.8.jar' if (root/'jars/160.8.jar').exists() else root.parent/'universal/jars/160.8.jar')).resolve()
assert hashlib.sha256(jar.read_bytes()).hexdigest()=='faeaf247a8b622de940181a96cb21cb20692d3c3da4e8ac3f79cb4af5059aa6c'
out=Path('build');out.mkdir(exist_ok=True)
from versions import bands,artifact
def write(name,items):
 with zipfile.ZipFile(out/name,'w') as z:
  for k,v in items.items():
   info=zipfile.ZipInfo(k,(2026,1,1,0,0,0));info.compress_type=zipfile.ZIP_DEFLATED;z.writestr(info,v)
 print(name,hashlib.sha256((out/name).read_bytes()).hexdigest())
for kind in sys.argv[1:] or ['server','client']:
 src='client' if kind=='client' else 'src'
 with tempfile.TemporaryDirectory(dir=out) as tmp:
  # Embed the same UTF-8 message table in Java and Android bytecode.
  table=Path(tmp)/'Dictionary.java'
  rows=Path('locale/en.tsv').read_text('utf8').splitlines()
  pairs=[r.split('\t',1) for r in rows if r]
  assert all(len(p)==2 and p[0] for p in pairs) and len(dict(pairs))==len(pairs)
  table.write_text('package coopclock; final class Dictionary{static final String[] entries={'+','.join(json.dumps(x,ensure_ascii=False) for p in pairs for x in p)+'};}', 'utf8')
  sp.run(['javac','-J-Duser.language=en','-encoding','utf8','--release','8','-proc:none','-cp',str(jar),'-d',tmp,str(table)]+[str(p) for d in (src,'shared') for p in sorted(Path(d).rglob('*.java'))],check=True)
  files={p.relative_to(tmp).as_posix():p.read_bytes() for p in sorted(Path(tmp).rglob('*.class'))}
  assert all(k.startswith(('cooptech/','coopclock/','coopcampaign/')) for k in files)
  files['META-INF/LICENSE']=Path('LICENSE').read_bytes()
  if kind=='client':
   if not Path('r8.jar').exists() or hashlib.sha256(Path('r8.jar').read_bytes()).hexdigest()!='4733945987ee0a840fafc34080b135259e01678412e07212b23f706334290294':
    raise SystemExit('Expected com.android.tools:r8:8.5.35 at r8.jar. See BUILD.md')
   sp.run(['java','-cp','r8.jar','com.android.tools.r8.D8','--release','--min-api','21','--lib',os.environ['JAVA_HOME'],'--classpath',str(jar),'--output',tmp]+[str(Path(tmp)/k) for k in files if k.endswith('.class')],check=True)
   files['classes.dex']=(Path(tmp)/'classes.dex').read_bytes()
   assert not (Path(tmp)/'classes2.dex').exists()
   for floor,end in bands:
    files['mod.hjson']=Path('client/mod.hjson').read_text('utf-8-sig').replace('minGameVersion: 140',f'minGameVersion: {floor}').encode('utf8')
    write(artifact(floor),files)
  else:
   files['plugin.hjson']=Path('plugin.hjson').read_text('utf-8-sig').encode('utf8')
   files['coopcampaign/bundle_zh_CN.properties']=Path('locale/zh_CN.properties').read_bytes()
   files['coopcampaign/bundle.properties']=b''
   write('CoopCampaign-Parallel-140-160.8.jar',files)

