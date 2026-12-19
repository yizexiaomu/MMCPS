"""Exercise world creation and checkpoint reload against stock headless servers."""
from play import *
def run(v):
 with tempfile.TemporaryDirectory(dir=base/'build',ignore_cleanup_errors=True) as tmp,(base/'build'/('battle-'+v+'.log')).open('w',encoding='utf8') as log:
  mods=Path(tmp)/'config/mods';mods.mkdir(parents=True);shutil.copy2(servermod,mods)
  s=Process(tmp,log,'-Xmx2000m','-jar',stock/(v+'.jar'),'config port '+available_port())
  try:
   s.expect('MMCPS 0.1.4-dev2')
   for mode in ['duel','siege']:
    s.cmd('war start '+mode,'PvP ready '+mode)
    original=s.cmd('war inspect','mask=3')
    assert 'waves=false' in original
    s.cmd('war pause on','暂停')
    s.cmd('war save','PvP saved')
    s.cmd('war stop','war resume')
    s.cmd('war resume','PvP ready '+mode)
    s.cmd('war status','暂停')
    s.cmd('war pause off','运行')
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
