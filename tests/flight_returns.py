"""Returning units, stale raiders, opposing cargo, and an occupied landing site."""
from war import check
from time import sleep,monotonic
import re,sys
def returns(v,mode,s,a,b,teams,act,stats,read):
 def cmd(i,raw,want):
  line=s.cmd('fixture send '+str(i)+' '+raw,'RESULT ')
  assert want in line,(raw,want,line)
  return line
 def count(where,n,side=0,op='count',*checks):
  line=s.cmd(f'fixture {op} {where} {side}','FIXTURE '+op+' '+where)
  for text in (f'units={n} ',*checks):assert text in line,(where,text,line)
  return tuple(int(re.search(k+r'=(\d+)',line)[1]) if k+'=' in line else 0 for k in ('copper','lead','flags'))
 def wait():
  end=monotonic()+22
  while monotonic()<end:
   line=s.cmd('war flights','[I]')
   if '暂无在途运输' in line:return
   sleep(.3)
  raise AssertionError(line)
 s.cmd('war fronts 3','交火上限 3')
 s.cmd('war exp hold 60','连续控制秒数 60')
 s.cmd('fixture fill','FIXTURE filled')
 cmd(1,'launch groundZero shard copper=100','已着陆')
 cmd(0,'launch frozenForest shard copper=70','已着陆')
 s.cmd('fixture fill','FIXTURE filled')
 count('first',4,0,'army:flare:4')
 count('frozenForest',2,0,'army:dagger:2')
 before=count('first',4)
 s.cmd('war exp mode direct','登陆方式 direct')
 s.cmd('war exp warning 5','进攻预警秒数 5')
 # Warning only. Delay must still be real, and the defenders can obstruct the pad.
 cmd(0,'launch groundZero shard copper=50 unit.flare=2','预计抵达 5s')
 cmd(1,'flights','进攻预警')
 count('groundZero',0,1,'block','core=true')
 count('groundZero',0);count('first',2)
 wait()
 assert count('first',4)==before
 count('groundZero',0,0,'count','core=false')
 s.cmd('war status','交火 1/3')
 s.cmd('war exp mode auto','登陆方式 auto')
 s.cmd('war exp warning off','进攻预警秒数 off')
 s.cmd('war exp travel 4','跨区运输秒数 4')
 # A neutral launch must travel too, but may not reserve a combat front.
 cmd(0,'launch biomassFacility shard copper=20','运输在途')
 cmd(1,'flights','暂无在途')
 s.cmd('war status','交火 1/3')
 cmd(1,'launch biomassFacility shard','已有运输在途')
 count('biomassFacility',0,0,'count','core=false')
 wait();count('biomassFacility',0,0,'count','core=true','copper=20')
 s.cmd('fixture fill','FIXTURE filled')
 # A supply trip which loses its target must return the actual cargo and units.
 before=count('first',4)
 cmd(0,'reinforce biomassFacility copper=42 unit.flare=2','运输在途')
 count('first',2);count('biomassFacility',0,0,'lose','core=false')
 wait()
 assert count('first',4)==before
 # If a destination falls in transit, the committed sources get individual refunds.
 c2=count('frozenForest',2)
 cmd(0,'invade groundZero shard unit.flare=2 from.frozenForest.dagger=2 pilots=1 copper=75','运输在途')
 count('first',2);count('frozenForest',0);count('groundZero',0,1,'lose','core=false')
 wait()
 assert count('first',4)==before and count('frozenForest',2)==c2
 count('groundZero',0)
 s.cmd('war status','交火 1/3')
 s.cmd('war save','PvP saved');s.cmd('war stop','war resume');s.cmd('war resume','PvP ready duel')
 s.cmd('war flights','暂无在途运输')
 for peer in (a,b):
  act(peer,'close');peer.send('join');s.expect('PvP join team=',35);sleep(1.4)
 assert count('first',4)==before
 print('PASS warning-only, blocked pad, neutral reservation, denied second launcher, supply and mixed-source returns, exact refunds after restart',v,flush=True)
if __name__=='__main__':check(sys.argv[1] if len(sys.argv)>1 else '160.8','duel',returns)
