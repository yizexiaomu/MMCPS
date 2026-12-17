"""Exercise world creation and checkpoint reload against stock headless servers."""
from play import *
def run(v):
 with tempfile.TemporaryDirectory(dir=base/'build',ignore_cleanup_errors=True) as tmp,(base/'build'/('battle-'+v+'.log')).open('w',encoding='utf8') as log:
  mods=Path(tmp)/'config/mods';mods.mkdir(parents=True);shutil.copy2(servermod,mods)
  s=Process(tmp,log,'-Xmx2000m','-jar',stock/(v+'.jar'),'config port '+available_port())
  try:
   s.expect('Coop Campaign 0.1.2-dev')
   for mode in ['duel','siege']:
    s.cmd('war start '+mode,'PvP ready '+mode)
    original=s.cmd('war inspect','mask=3')
    assert 'waves=false' in original
    s.cmd('war save','PvP saved')
    s.cmd('war stop','war resume')
    s.cmd('war resume','PvP ready '+mode)
    restored=s.cmd('war inspect','mask=3')
    assert original.split('mask=')[1]==restored.split('mask=')[1],(original,restored)
    s.cmd('war stop','war resume')
   s.cmd('campaign','战役就绪')
   s.cmd('war start duel','PvP ready duel')
   s.cmd('war stop','war resume')
   s.cmd('campaign','战役就绪')
   assert not any('[E]' in line for line in s.lines)
   print('PASS battle',v,flush=True)
  finally:s.close()
if __name__=='__main__':
 with cf.ThreadPoolExecutor(max_workers=3) as pool:list(pool.map(run,sys.argv[1:] or ['160.8']))
