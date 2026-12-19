"""Concurrent hostile relief and defensive supplies, with the raid wiped out before delivery."""
from war import check
from time import sleep
def relief(v,mode,s,a,b,teams,act,stats,read):
 def do(i,line,part):
  raw=s.cmd(f'fixture send {i} {line}','RESULT ')
  assert part in raw,(line,part,raw)
  return raw
 def count(place,i,n,*extra):
  row=s.cmd(f'fixture count {place} {i}','FIXTURE count ')
  for phrase in (f'units={n} ',*extra):assert phrase in row,(phrase,row)
 s.cmd('war fronts 2','交火上限 2')
 s.cmd('war exp hold 60','连续控制秒数 60')
 s.cmd('war exp points 4','每批兵力点数 4')
 s.cmd('fixture fill','FIXTURE filled')
 do(1,'launch groundZero shard copper=80','已着陆')
 for team,kind,n in [(0,'flare',4),(0,'zenith',1),(1,'flare',3)]:
  s.cmd(f'fixture army:{kind}:{n} first {team}','FIXTURE army')
 do(0,'invade groundZero shard unit.flare=2','先遣队已抵达')
 s.cmd('war exp points 1','每批兵力点数 1')
 s.cmd('war exp travel 10','跨区运输秒数 10')
 s.cmd('war exp warning 10','进攻预警秒数 10')
 do(0,'reinforce groundZero unit.zenith=1 unit.flare=1','兵力点数超限 5 / 4')
 do(0,'reinforce groundZero unit.zenith=1','运输在途')
 do(1,'flights','进攻预警')
 do(1,'reinforce groundZero unit.flare=1 copper=32','运输在途')
 do(1,'reinforce groundZero unit.flare=1','已有运输在途')
 do(0,'reinforce groundZero unit.flare=1','已有运输在途')
 s.cmd('war status','交火 2/2')
 s.cmd('war pause on','暂停')
 s.cmd('war save','PvP saved');s.cmd('war stop','war resume');s.cmd('war resume','PvP ready duel')
 count('first',0,2,'flare=2');count('first',1,2)
 count('groundZero',0,2,'flare=2')
 s.cmd('fixture wipe groundZero 0','units=0')
 s.cmd('war pause off','运行')
 sleep(2)
 s.cmd('war status','交火 1/2')
 for i in range(50):
  if '暂无在途运输' in s.cmd('war flights','[I]'):break
  sleep(.4)
 else:raise AssertionError('Pending deliveries')
 count('groundZero',0,0,'core=false');count('groundZero',1,1,'core=true','copper=112')
 count('first',0,3,'zenith=1','flare=2','flags=3');count('first',1,2)
 print('PASS opposing shipments, retained raid budget, relief return after wipeout, defender receipt, no duplicated front',flush=True)
if __name__=='__main__':check('160.8','duel',relief)
