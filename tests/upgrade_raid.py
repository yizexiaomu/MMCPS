"""Create an unfinished duel with the supplied dev2 artifact. Replace only the plugin."""
import war,fixture,sys
from pathlib import Path
from play import Process,available_port,stock,servermod,sleep

def upgrade(v,mode,s,a,b,teams,act,stats,read):
 assert any('MMCPS 0.1.4-dev2' in line for line in s.lines)
 s.cmd('war fronts 2','交火上限 2')
 s.cmd('war exp hold 60','连续控制秒数 60')
 s.cmd('fixture fill','FIXTURE filled')
 s.cmd('fixture send 1 launch groundZero shard','RESULT 已着陆')
 s.cmd('fixture army:zenith:4 first 0','units=4')
 s.cmd('fixture send 0 invade groundZero shard unit.zenith=4 copper=90','RESULT 先遣队已抵达')
 s.cmd('war pause on','暂停');sleep(.45)
 snap=s.cmd('fixture report','REPORT 0').split('REPORT 0')[1]
 s.cmd('war save','PvP saved');s.cmd('war stop','war resume');s.close()
 mods=s.testdir/'config/mods'
 fixture.servermod=servermod
 fixture.inject(mods,v)
 new=Process(s.testdir,s.log,'-Xmx2200m','-jar',stock/(v+'.jar'),'config port '+available_port())
 try:
  new.expect('MMCPS 0.1.4-dev3',45)
  new.cmd('war resume','PvP ready duel')
  new.cmd('war flights','暂无在途运输')
  assert snap==new.cmd('fixture report','REPORT 0').split('REPORT 0')[1]
  line=new.cmd('fixture count groundZero 0','FIXTURE count')
  assert 'units=4 ' in line and 'flags=4 ' in line and 'zenith=4' in line
  new.cmd('war pause off','运行')
  new.cmd('fixture wipe groundZero 0','units=0');sleep(1.5)
  line=new.cmd('fixture count first 0','FIXTURE count')
  assert 'units=0 ' in line and 'copper=3200' in line and 'lead=3100' in line,line
  new.cmd('war status','交火 1/2')
  assert not any('[E]' in line for line in new.lines)
  print('PASS migrated live dev2 expedition, progress, flags, exact refund on failure',flush=True)
 finally:new.close()
if __name__=='__main__':
 old=Path(sys.argv[1]).resolve()
 assert old.name==servermod.name and old!=servermod
 fixture.servermod=war.servermod=old
 war.check('160.8','duel',upgrade)
