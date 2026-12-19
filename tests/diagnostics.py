"""Compare Java mod metadata and content IDs across isolated launches."""
from play import *
import zipfile,json
def run(v='160.8'):
 with tempfile.TemporaryDirectory(dir=base/'build',ignore_cleanup_errors=True) as tmp,(base/'build'/('diagnostics-'+v+'.log')).open('w',encoding='utf8') as log:
  mods=Path(tmp)/'config/mods';mods.mkdir(parents=True);shutil.copy2(servermod,mods)
  def sample(name,version,deps):
   with zipfile.ZipFile(mods/(name+'.zip'),'w') as z:
    z.writestr('mod.json',json.dumps(dict(name=name,version=version,minGameVersion='140',dependencies=deps)))
  def host():
   s=Process(tmp,log,'-Xmx1400m','-jar',stock/(v+'.jar'),'config port '+available_port())
   s.expect('MMCPS 0.1.4-dev2',40);return s
  sample('alpha','1',[]);sample('beta','1',[])
  s=host()
  try:s.cmd('campmods','模组诊断');s.expect('alpha · 1');s.expect('beta · 1')
  finally:s.close()
  (mods/'beta.zip').unlink();sample('alpha','2',[]);sample('needsbeta','1',['beta'])
  s=host()
  try:
   s.cmd('campmods','模组诊断')
   s.expect('缺少依赖 needsbeta');s.expect('模组版本变化 alpha 1 → 2');s.expect('缺少上次的模组 beta')
   s.cmd('campmods accept','模组诊断');s.expect('alpha · 2')
   print('PASS missing dependency and baseline change',v,flush=True)
  finally:s.close()
if __name__=='__main__':run(*sys.argv[1:])
