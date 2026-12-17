"""Open each won save using a clean copy of the actual release plugin."""
from play import *
import json
def check(folder):
 source=Path(folder).resolve()
 record=json.loads((source/'pass.json').read_text(encoding='utf8'))
 planet=record['planet'];names=record['victories']
 assert len(names)==len(set(names))==record['held']
 digest=hashlib.sha256(servermod.read_bytes()).hexdigest()
 with tempfile.TemporaryDirectory(dir=base/'build',prefix='reload-',ignore_cleanup_errors=True) as tmp,(source/'reload.log').open('w',encoding='utf8') as log:
  cfg=Path(tmp)/'config'
  shutil.copytree(source/'config',cfg,ignore=shutil.ignore_patterns('mods','logs'))
  (cfg/'mods').mkdir();shutil.copy2(servermod,cfg/'mods')
  print('TEST',digest,file=log)
  s=Process(tmp,log,'-Xmx2500m','-jar',stock/'160.8.jar','config port '+available_port())
  verified=[]
  try:
   s.expect('port set to',45)
   for name in names:
    s.send('campaign '+planet+' '+name);s.expect('战役就绪',70)
    s.expect('已占领 · 基地 '+str(len(names)))
    line=s.cmd('js "LOADED "+Vars.state.rules.sector.preset.name+" "+Vars.state.rules.sector.info.wasCaptured+" "+Vars.state.rules.defaultTeam.cores().size+" "+Vars.state.gameOver','LOADED ')
    n,captured,cores,over=line.split('LOADED ')[1].split()
    assert n==name and captured=='true' and int(cores)>0 and over=='false',line
    s.cmd('campsave','Campaign saved')
    verified.append([name,int(cores)])
   assert not any('Exception' in l or '[E]' in l for l in s.lines)
   (source/'reload.json').write_text(json.dumps(dict(sha256=digest,planet=planet,verified=verified),indent=2),encoding='utf8')
   print('PASS reload',planet,len(verified),flush=True)
  finally:s.close()
if __name__=='__main__':
 for path in sys.argv[1:]:check(path)
