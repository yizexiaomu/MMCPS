"""Use an older plugin supplied locally. Only a newly generated disposable campaign is touched."""
from play import *
def run(old):
 v='160.8'
 with tempfile.TemporaryDirectory(dir=base/'build',ignore_cleanup_errors=True) as tmp,(base/'build/upgrade014.log').open('w',encoding='utf8') as log:
  config=Path(tmp)/'config';mods=config/'mods';mods.mkdir(parents=True)
  def start():
   s=Process(tmp,log,'-Xmx2200m','-jar',stock/(v+'.jar'),'config port '+available_port()+',campaign')
   s.expect('战役就绪',40);return s
  shutil.copy2(old,mods)
  s=start()
  try:
   s.cmd('js Vars.state.rules.defaultTeam.items().set(Items.copper,2200)','undefined')
   s.cmd('research conveyor','已解锁');s.cmd('multi on','并行模式已开启')
   s.cmd('multi open erekir','已开放 erekir');s.cmd('multi off home','集合 serpulo')
   s.cmd('campsave','Campaign saved')
  finally:s.close()
  (mods/Path(old).name).unlink()
  shutil.copy2(servermod,mods);s=start()
  try:
   assert any('MMCPS 0.1.4-dev2' in line for line in s.lines)
   s.cmd('research conveyor','没有重复扣料')
   s.cmd('js "STOCK "+Vars.state.rules.defaultTeam.items().get(Items.copper)','STOCK 2195')
   s.cmd('multi on','并行模式已开启');s.cmd('multi open erekir','已开放 erekir')
   s.cmd('campbackup save erekir 10','已备份');s.cmd('camplife sleep erekir 10','已休眠')
   s.cmd('camplife wake erekir 10','已开放 erekir')
   s.cmd('multi off home','集合 serpulo')
   assert not any('[E]' in line for line in s.lines)
   print('PASS',Path(old).name,'-> 0.1.4-dev2 on stock 160.8, research, inventory, second world and backups')
  finally:s.close()
if __name__=='__main__':run(*sys.argv[1:])
