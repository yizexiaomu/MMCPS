"""Fail after actual spawn and before publication. The durable manifest may land exactly once."""
from war import check
from time import sleep
def interrupt(v,mode,s,a,b,teams,act,stats,read):
 def cmd(i,action,part):
  line=s.cmd(f'fixture send {i} {action}','RESULT ')
  assert part in line,(action,line)
 def verify(where,n,*tokens):
  line=s.cmd('fixture count '+where+' 0','FIXTURE count '+where)
  for key in (f'units={n} ',*tokens):assert key in line,(key,line)
 s.cmd('war fronts 2','交火上限 2');s.cmd('war exp hold 60','连续控制秒数 60')
 s.cmd('war exp attacksize unlimited','双队强攻每批上限 unlimited')
 s.cmd('fixture fill','FIXTURE filled')
 cmd(1,'launch groundZero shard','已着陆')
 s.cmd('fixture army:flare:1025 first 0','units=1025')
 s.cmd('war exp points 1025','每批兵力点数 1025')
 s.cmd('war exp travel 5','跨区运输秒数 5')
 cmd(0,'invade groundZero shard unit.flare=all copper=80','调兵 1025')
 verify('first',0,'copper=2120','lead=2300')
 verify('groundZero',0,'core=false')
 s.cmd('war pause on','暂停')
 s.cmd('fixture army:zenith:1 first 0','units=1')
 s.cmd('fixture failarrival groundZero','FIXTURE failarrival')
 s.cmd('war pause off','运行')
 s.expect('Injected arrival failure',25)
 for i in range(2):s.expect('Sector recovered serpulo',50)
 sleep(2)
 for i in range(30):
  if '暂无在途' in s.cmd('war flights','[I]'):break
  sleep(.4)
 else:raise AssertionError('No settlement after crash')
 s.cmd('war pause on','暂停');sleep(.4)
 verify('first',1,'zenith=1','copper=2120','lead=2300')
 verify('groundZero',1025,'core=false','flags=1025','flare=1025')
 s.cmd('war save','PvP saved');s.cmd('war stop','war resume');s.cmd('war resume','PvP ready duel')
 verify('first',1,'zenith=1','copper=2120','lead=2300')
 verify('groundZero',1025,'core=false','flags=1025','flare=1025')
 s.cmd('war flights','暂无在途运输')
 print('PASS injected arrival failure, 1,025 units, exactly one flight and one debit after recovery and restart',flush=True)
if __name__=='__main__':check('160.8','duel',interrupt)
